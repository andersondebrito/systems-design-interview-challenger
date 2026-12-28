package io.github.systemsdesignchallenger.messaging.application;

import io.github.systemsdesignchallenger.messaging.domain.ClientMessageId;
import io.github.systemsdesignchallenger.messaging.domain.Conversation;
import io.github.systemsdesignchallenger.messaging.domain.DeliveryState;
import io.github.systemsdesignchallenger.messaging.domain.HistoryCursor;
import io.github.systemsdesignchallenger.messaging.domain.MemberId;
import io.github.systemsdesignchallenger.messaging.domain.Message;
import io.github.systemsdesignchallenger.messaging.domain.MessageEvent;
import io.github.systemsdesignchallenger.messaging.domain.MessageText;
import io.github.systemsdesignchallenger.messaging.domain.MessagingException;
import io.github.systemsdesignchallenger.messaging.domain.PageLimit;
import io.github.systemsdesignchallenger.messaging.domain.PairKey;
import io.github.systemsdesignchallenger.messaging.domain.ReadWatermark;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import tools.jackson.databind.ObjectMapper;

public final class MessagingService {
  private static final Logger log = LoggerFactory.getLogger(MessagingService.class);

  private final MessagingStore store;
  private final UnitOfWork unitOfWork;
  private final Clock clock;
  private final ObjectMapper mapper;
  private final MessagingMetrics metrics;
  private final FailSwitch failSwitch;

  public MessagingService(
      MessagingStore store,
      UnitOfWork unitOfWork,
      Clock clock,
      ObjectMapper mapper,
      MessagingMetrics metrics,
      FailSwitch failSwitch) {
    this.store = store;
    this.unitOfWork = unitOfWork;
    this.clock = clock;
    this.mapper = mapper;
    this.metrics = metrics;
    this.failSwitch = failSwitch;
  }

  public ConversationView create(MemberId actor, String peerRaw) {
    MemberId peer = MemberId.parse(peerRaw);
    PairKey pair = PairKey.of(actor, peer);
    return unitOfWork.call(() -> store.findByPair(pair)
        .map(this::view)
        .orElseGet(() -> {
          Instant now = clock.instant();
          Conversation conversation = new Conversation(
              UUID.randomUUID(), pair, Set.of(actor, peer), 0, now);
          try {
            store.insert(conversation);
          } catch (RuntimeException ex) {
            return store.findByPair(pair).map(this::view).orElseThrow(() -> ex);
          }
          metrics.record("create", "accepted");
          log.info("Created conversation id={}", conversation.id());
          return view(conversation);
        }));
  }

  public MessageView send(MemberId actor, UUID conversationId, String clientMessageIdRaw, String textRaw) {
    ClientMessageId clientMessageId = ClientMessageId.parse(clientMessageIdRaw);
    MessageText text = new MessageText(textRaw);
    return unitOfWork.call(() -> {
      Conversation conversation = requireMember(actor, conversationId, true);
      return store.findByClientId(conversationId, actor, clientMessageId.value())
          .map(existing -> {
            if (!existing.text().equals(text)) {
              throw new MessagingException(
                  MessagingException.Kind.IDEMPOTENCY_CONFLICT, "Client message id reused with different text");
            }
            metrics.record("send", "replay");
            return view(existing, actor);
          })
          .orElseGet(() -> {
            long sequence = conversation.allocateSequence();
            failSwitch.tripIfArmed();
            Instant now = clock.instant();
            Message message = new Message(
                UUID.randomUUID(), conversationId, actor, clientMessageId, sequence, text, now);
            store.updateSequence(conversationId, sequence);
            store.insertMessage(message);
            MessageEvent event = MessageEvent.persisted(
                now, correlationId(), conversationId, message.id(), sequence, actor.value());
            store.insertOutbox(event, mapper.writeValueAsString(event));
            metrics.record("send", "persisted");
            log.info("Persisted message id={} conversation={} sequence={}", message.id(), conversationId, sequence);
            return view(message, actor);
          });
    });
  }

  public HistoryPage history(MemberId actor, UUID conversationId, String beforeRaw, Integer limitRaw) {
    HistoryCursor cursor = HistoryCursor.parse(beforeRaw);
    PageLimit limit = PageLimit.parse(limitRaw);
    return unitOfWork.call(() -> {
      requireMember(actor, conversationId, false);
      List<Message> rows = store.history(
          conversationId, cursor == null ? null : cursor.beforeSequence(), limit.value() + 1);
      boolean more = rows.size() > limit.value();
      List<Message> page = more ? rows.subList(0, limit.value()) : rows;
      List<MessageView> views = new ArrayList<>();
      for (Message message : page) {
        views.add(view(message, actor));
      }
      String nextBefore = more ? Long.toString(page.getLast().sequence()) : null;
      metrics.record("history", "ok");
      return new HistoryPage(views, nextBefore);
    });
  }

  public ReadReceiptView read(MemberId actor, UUID conversationId, long sequence) {
    return unitOfWork.call(() -> {
      Conversation conversation = requireMember(actor, conversationId, true);
      ReadWatermark current = store.watermark(conversationId, actor);
      ReadWatermark next = current.advance(sequence, conversation.nextSequence());
      store.saveWatermark(conversationId, actor, next);
      metrics.record("read", next.sequence() == current.sequence() ? "unchanged" : "advanced");
      log.info("Read receipt conversation={} member={} sequence={}", conversationId, actor.value(), next.sequence());
      return new ReadReceiptView(conversationId, actor.value(), next.sequence());
    });
  }

  public static int statusOf(MessagingException ex) {
    return switch (ex.kind()) {
      case INVALID_REQUEST -> 400;
      case NOT_FOUND -> 404;
      case CONFLICT, IDEMPOTENCY_CONFLICT -> 409;
    };
  }

  private Conversation requireMember(MemberId actor, UUID conversationId, boolean lock) {
    Conversation conversation = (lock ? store.lock(conversationId) : store.find(conversationId))
        .orElseThrow(() -> new MessagingException(MessagingException.Kind.NOT_FOUND, "Conversation not found"));
    conversation.requireMember(actor);
    return conversation;
  }

  private ConversationView view(Conversation conversation) {
    return new ConversationView(
        conversation.id(),
        conversation.members().stream().map(MemberId::value).sorted().toList(),
        conversation.createdAt());
  }

  private MessageView view(Message message, MemberId reader) {
    DeliveryState state = DeliveryState.PERSISTED;
    if (store.projected(message.id())) {
      state = DeliveryState.DELIVERED;
    }
    long peerRead = store.peerWatermark(message.conversationId(), message.senderId());
    if (peerRead >= message.sequence()) {
      state = DeliveryState.READ;
    }
    return new MessageView(
        message.id(),
        message.conversationId(),
        message.senderId().value(),
        message.clientMessageId().value(),
        message.sequence(),
        message.text().value(),
        state.name(),
        message.createdAt());
  }

  private static String correlationId() {
    String current = MDC.get("correlationId");
    return current == null || current.isBlank() ? UUID.randomUUID().toString() : current;
  }
}
