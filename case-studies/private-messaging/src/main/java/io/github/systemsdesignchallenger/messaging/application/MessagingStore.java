package io.github.systemsdesignchallenger.messaging.application;

import io.github.systemsdesignchallenger.messaging.domain.Conversation;
import io.github.systemsdesignchallenger.messaging.domain.MemberId;
import io.github.systemsdesignchallenger.messaging.domain.Message;
import io.github.systemsdesignchallenger.messaging.domain.MessageEvent;
import io.github.systemsdesignchallenger.messaging.domain.PairKey;
import io.github.systemsdesignchallenger.messaging.domain.ReadWatermark;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MessagingStore {
  Optional<Conversation> findByPair(PairKey pairKey);

  Optional<Conversation> find(UUID id);

  Optional<Conversation> lock(UUID id);

  void insert(Conversation conversation);

  void updateSequence(UUID conversationId, long nextSequence);

  Optional<Message> findByClientId(UUID conversationId, MemberId sender, String clientMessageId);

  void insertMessage(Message message);

  List<Message> history(UUID conversationId, Long beforeSequence, int limitPlusOne);

  ReadWatermark watermark(UUID conversationId, MemberId member);

  long peerWatermark(UUID conversationId, MemberId member);

  void saveWatermark(UUID conversationId, MemberId member, ReadWatermark watermark);

  void insertOutbox(MessageEvent event, String payload);

  List<OutboxRecord> claimUnpublished(int limit);

  void markPublished(UUID eventId, Instant now);

  boolean inboxContains(UUID eventId);

  void insertInbox(UUID eventId, Instant now);

  void insertProjection(UUID messageId, UUID conversationId, long sequence, Instant now);

  boolean projected(UUID messageId);

  int messageCount(UUID conversationId);

  record OutboxRecord(UUID eventId, String partitionKey, String payload) {}
}
