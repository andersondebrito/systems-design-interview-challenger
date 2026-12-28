package io.github.systemsdesignchallenger.messaging.adapters.out.postgres;

import io.github.systemsdesignchallenger.messaging.application.MessagingStore;
import io.github.systemsdesignchallenger.messaging.domain.ClientMessageId;
import io.github.systemsdesignchallenger.messaging.domain.Conversation;
import io.github.systemsdesignchallenger.messaging.domain.MemberId;
import io.github.systemsdesignchallenger.messaging.domain.Message;
import io.github.systemsdesignchallenger.messaging.domain.MessageEvent;
import io.github.systemsdesignchallenger.messaging.domain.MessageText;
import io.github.systemsdesignchallenger.messaging.domain.PairKey;
import io.github.systemsdesignchallenger.messaging.domain.ReadWatermark;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

public final class JdbcMessagingStore implements MessagingStore {
  private final JdbcClient jdbc;

  public JdbcMessagingStore(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public Optional<Conversation> findByPair(PairKey pairKey) {
    return jdbc.sql("SELECT id FROM conversations WHERE pair_key = :pair")
        .param("pair", pairKey.value())
        .query(UUID.class)
        .optional()
        .flatMap(this::find);
  }

  @Override
  public Optional<Conversation> find(UUID id) {
    return load(id, false);
  }

  @Override
  public Optional<Conversation> lock(UUID id) {
    return load(id, true);
  }

  @Override
  public void insert(Conversation conversation) {
    jdbc.sql("INSERT INTO conversations (id, pair_key, next_sequence, created_at) VALUES (:id, :pair, :seq, :created)")
        .param("id", conversation.id())
        .param("pair", conversation.pairKey().value())
        .param("seq", conversation.nextSequence())
        .param("created", ts(conversation.createdAt()))
        .update();
    for (MemberId member : conversation.members()) {
      jdbc.sql("INSERT INTO conversation_members (conversation_id, member_id, read_sequence) VALUES (:id, :member, 0)")
          .param("id", conversation.id())
          .param("member", member.value())
          .update();
    }
  }

  @Override
  public void updateSequence(UUID conversationId, long nextSequence) {
    jdbc.sql("UPDATE conversations SET next_sequence = :seq WHERE id = :id")
        .param("seq", nextSequence)
        .param("id", conversationId)
        .update();
  }

  @Override
  public Optional<Message> findByClientId(UUID conversationId, MemberId sender, String clientMessageId) {
    return jdbc.sql("""
        SELECT * FROM messages
        WHERE conversation_id = :conversation AND sender_id = :sender AND client_message_id = :client
        """)
        .param("conversation", conversationId)
        .param("sender", sender.value())
        .param("client", clientMessageId)
        .query(this::mapMessage)
        .optional();
  }

  @Override
  public void insertMessage(Message message) {
    jdbc.sql("""
        INSERT INTO messages (id, conversation_id, sender_id, client_message_id, sequence, body, created_at)
        VALUES (:id, :conversation, :sender, :client, :sequence, :body, :created)
        """)
        .param("id", message.id())
        .param("conversation", message.conversationId())
        .param("sender", message.senderId().value())
        .param("client", message.clientMessageId().value())
        .param("sequence", message.sequence())
        .param("body", message.text().value())
        .param("created", ts(message.createdAt()))
        .update();
  }

  @Override
  public List<Message> history(UUID conversationId, Long beforeSequence, int limitPlusOne) {
    if (beforeSequence == null) {
      return jdbc.sql("""
          SELECT * FROM messages WHERE conversation_id = :conversation
          ORDER BY sequence DESC LIMIT :limit
          """)
          .param("conversation", conversationId)
          .param("limit", limitPlusOne)
          .query(this::mapMessage)
          .list();
    }
    return jdbc.sql("""
        SELECT * FROM messages WHERE conversation_id = :conversation AND sequence < :before
        ORDER BY sequence DESC LIMIT :limit
        """)
        .param("conversation", conversationId)
        .param("before", beforeSequence)
        .param("limit", limitPlusOne)
        .query(this::mapMessage)
        .list();
  }

  @Override
  public ReadWatermark watermark(UUID conversationId, MemberId member) {
    Long value = jdbc.sql("""
        SELECT read_sequence FROM conversation_members
        WHERE conversation_id = :conversation AND member_id = :member
        """)
        .param("conversation", conversationId)
        .param("member", member.value())
        .query(Long.class)
        .single();
    return new ReadWatermark(value == null ? 0 : value);
  }

  @Override
  public long peerWatermark(UUID conversationId, MemberId sender) {
    Long value = jdbc.sql("""
        SELECT COALESCE(MAX(read_sequence), 0) FROM conversation_members
        WHERE conversation_id = :conversation AND member_id <> :sender
        """)
        .param("conversation", conversationId)
        .param("sender", sender.value())
        .query(Long.class)
        .single();
    return value == null ? 0 : value;
  }

  @Override
  public void saveWatermark(UUID conversationId, MemberId member, ReadWatermark watermark) {
    jdbc.sql("""
        UPDATE conversation_members SET read_sequence = :seq
        WHERE conversation_id = :conversation AND member_id = :member AND read_sequence < :seq
        """)
        .param("seq", watermark.sequence())
        .param("conversation", conversationId)
        .param("member", member.value())
        .update();
  }

  @Override
  public void insertOutbox(MessageEvent event, String payload) {
    jdbc.sql("""
        INSERT INTO outbox (event_id, conversation_id, partition_key, payload, created_at)
        VALUES (:id, :conversation, :key, :payload, :created)
        """)
        .param("id", event.eventId())
        .param("conversation", event.conversationId())
        .param("key", event.conversationId().toString())
        .param("payload", payload)
        .param("created", ts(event.occurredAt()))
        .update();
  }

  @Override
  public List<OutboxRecord> claimUnpublished(int limit) {
    return jdbc.sql("""
        SELECT event_id, partition_key, payload FROM outbox
        WHERE published_at IS NULL
        ORDER BY created_at, event_id
        FOR UPDATE SKIP LOCKED
        LIMIT :limit
        """)
        .param("limit", limit)
        .query((rs, row) -> new OutboxRecord(
            rs.getObject("event_id", UUID.class), rs.getString("partition_key"), rs.getString("payload")))
        .list();
  }

  @Override
  public void markPublished(UUID eventId, Instant now) {
    jdbc.sql("UPDATE outbox SET published_at = :now WHERE event_id = :id")
        .param("now", ts(now))
        .param("id", eventId)
        .update();
  }

  @Override
  public boolean inboxContains(UUID eventId) {
    Integer count = jdbc.sql("SELECT COUNT(*) FROM consumer_inbox WHERE event_id = :id")
        .param("id", eventId)
        .query(Integer.class)
        .single();
    return count != null && count > 0;
  }

  @Override
  public void insertInbox(UUID eventId, Instant now) {
    jdbc.sql("INSERT INTO consumer_inbox (event_id, processed_at) VALUES (:id, :now)")
        .param("id", eventId)
        .param("now", ts(now))
        .update();
  }

  @Override
  public void insertProjection(UUID messageId, UUID conversationId, long sequence, Instant now) {
    jdbc.sql("""
        INSERT INTO delivery_projection (message_id, conversation_id, sequence, delivered_at)
        VALUES (:message, :conversation, :sequence, :now)
        ON CONFLICT (message_id) DO NOTHING
        """)
        .param("message", messageId)
        .param("conversation", conversationId)
        .param("sequence", sequence)
        .param("now", ts(now))
        .update();
  }

  @Override
  public boolean projected(UUID messageId) {
    Integer count = jdbc.sql("SELECT COUNT(*) FROM delivery_projection WHERE message_id = :id")
        .param("id", messageId)
        .query(Integer.class)
        .single();
    return count != null && count > 0;
  }

  @Override
  public int messageCount(UUID conversationId) {
    Integer count = jdbc.sql("SELECT COUNT(*) FROM messages WHERE conversation_id = :id")
        .param("id", conversationId)
        .query(Integer.class)
        .single();
    return count == null ? 0 : count;
  }

  private Optional<Conversation> load(UUID id, boolean lock) {
    String sql = lock
        ? "SELECT id, pair_key, next_sequence, created_at FROM conversations WHERE id = :id FOR UPDATE"
        : "SELECT id, pair_key, next_sequence, created_at FROM conversations WHERE id = :id";
    return jdbc.sql(sql).param("id", id).query((rs, row) -> {
      UUID conversationId = rs.getObject("id", UUID.class);
      Set<MemberId> members = new HashSet<>();
      jdbc.sql("SELECT member_id FROM conversation_members WHERE conversation_id = :id")
          .param("id", conversationId)
          .query(String.class)
          .list()
          .forEach(member -> members.add(MemberId.parse(member)));
      return new Conversation(
          conversationId,
          new PairKey(rs.getString("pair_key")),
          members,
          rs.getLong("next_sequence"),
          rs.getTimestamp("created_at").toInstant());
    }).optional();
  }

  private Message mapMessage(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
    return new Message(
        rs.getObject("id", UUID.class),
        rs.getObject("conversation_id", UUID.class),
        MemberId.parse(rs.getString("sender_id")),
        ClientMessageId.parse(rs.getString("client_message_id")),
        rs.getLong("sequence"),
        new MessageText(rs.getString("body")),
        rs.getTimestamp("created_at").toInstant());
  }

  private static Timestamp ts(Instant instant) {
    return Timestamp.from(instant);
  }
}
