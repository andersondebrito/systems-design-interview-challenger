package io.github.systemsdesignchallenger.notifications.application;

import io.github.systemsdesignchallenger.notifications.domain.Channel;
import io.github.systemsdesignchallenger.notifications.domain.IdempotencyKey;
import io.github.systemsdesignchallenger.notifications.domain.Notification;
import io.github.systemsdesignchallenger.notifications.domain.NotificationEvent;
import io.github.systemsdesignchallenger.notifications.domain.NotificationException;
import io.github.systemsdesignchallenger.notifications.domain.OwnerId;
import io.github.systemsdesignchallenger.notifications.domain.Payload;
import io.github.systemsdesignchallenger.notifications.domain.Preference;
import io.github.systemsdesignchallenger.notifications.domain.Recipient;
import io.github.systemsdesignchallenger.notifications.domain.RequestFingerprint;
import io.github.systemsdesignchallenger.notifications.domain.Template;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import tools.jackson.databind.ObjectMapper;

public final class NotificationService {
  private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

  private final NotificationStore store;
  private final UnitOfWork unitOfWork;
  private final Clock clock;
  private final ObjectMapper mapper;
  private final NotificationMetrics metrics;

  public NotificationService(
      NotificationStore store,
      UnitOfWork unitOfWork,
      Clock clock,
      ObjectMapper mapper,
      NotificationMetrics metrics) {
    this.store = store;
    this.unitOfWork = unitOfWork;
    this.clock = clock;
    this.mapper = mapper;
    this.metrics = metrics;
  }

  public NotificationView get(OwnerId owner, UUID id) {
    Notification notification = store.find(id)
        .orElseThrow(() -> new NotificationException(NotificationException.Kind.NOT_FOUND, "Notification not found"));
    if (!notification.ownedBy(owner)) {
      throw new NotificationException(NotificationException.Kind.FORBIDDEN, "Notification belongs to another owner");
    }
    return NotificationView.from(notification);
  }

  public CommandResult create(
      OwnerId owner, String templateId, String channelRaw, String recipientRaw, Map<String, String> payloadRaw,
      String idempotencyKey) {
    Channel channel = Channel.parse(channelRaw);
    Recipient recipient = Recipient.parse(channel, recipientRaw);
    Payload payload = new Payload(payloadRaw == null ? Map.of() : payloadRaw);
    IdempotencyKey key = IdempotencyKey.parse(idempotencyKey);
    String hash = RequestFingerprint.of("CREATE", templateId, channel.name(), recipient.value(), payload.canonical());
    return unitOfWork.call(() -> replayOrRun(owner, "CREATE", key, hash, () -> {
      Instant now = clock.instant();
      Template template = store.findTemplate(templateId, 1, channel)
          .orElseThrow(() -> new NotificationException(NotificationException.Kind.INVALID_REQUEST, "Template is invalid"));
      Preference preference = store.findPreference(recipient.value(), channel)
          .orElse(new Preference(recipient.value(), channel, false));
      preference.requireConsent();
      String correlationId = correlationId();
      Notification notification = Notification.accept(
          UUID.randomUUID(), owner, template, recipient, payload, correlationId, now);
      store.insert(notification);
      writeEvent(notification, NotificationEvent.ACCEPTED, now);
      metrics.record("create", "accepted");
      log.info("Accepted notification id={} channel={}", notification.id(), notification.channel());
      return new CommandResult(202, write(NotificationView.from(notification)), false);
    }));
  }

  public CommandResult retry(OwnerId actor, UUID id, String idempotencyKey) {
    IdempotencyKey key = IdempotencyKey.parse(idempotencyKey);
    String hash = RequestFingerprint.of("RETRY", id.toString());
    return unitOfWork.call(() -> replayOrRun(actor, "RETRY", key, hash, () -> {
      Instant now = clock.instant();
      Notification current = store.lock(id)
          .orElseThrow(() -> new NotificationException(NotificationException.Kind.NOT_FOUND, "Notification not found"));
      Notification reopened = current.reopenForRetry(now);
      if (!store.updateIfVersion(reopened, current.version())) {
        throw new NotificationException(NotificationException.Kind.CONFLICT, "Notification changed concurrently");
      }
      store.insertAudit(UUID.randomUUID(), id, actor.value(), "RETRY", now);
      writeEvent(reopened, NotificationEvent.RETRY_DUE, now);
      metrics.record("retry", "accepted");
      log.info("Retried notification id={}", id);
      return new CommandResult(202, write(NotificationView.from(reopened)), false);
    }));
  }

  public BacklogView backlog() {
    Map<String, Integer> counts = store.countByStatus();
    counts.forEach(metrics::backlog);
    return new BacklogView(counts, store.unpublishedCount(), store.deadLetterCount());
  }

  public java.util.List<NotificationStore.DeadLetter> deadLetters() {
    return store.listDeadLetters();
  }

  public CommandResult replayDeadLetter(OwnerId actor, UUID eventId, String idempotencyKey) {
    IdempotencyKey key = IdempotencyKey.parse(idempotencyKey);
    String hash = RequestFingerprint.of("REPLAY", eventId.toString());
    return unitOfWork.call(() -> replayOrRun(actor, "REPLAY", key, hash, () -> {
      Instant now = clock.instant();
      NotificationStore.DeadLetter deadLetter = store.findDeadLetter(eventId)
          .orElseThrow(() -> new NotificationException(NotificationException.Kind.NOT_FOUND, "Dead letter not found"));
      if (deadLetter.replayedAt() != null) {
        throw new NotificationException(NotificationException.Kind.CONFLICT, "Dead letter was already replayed");
      }
      Notification current = store.lock(deadLetter.notificationId())
          .orElseThrow(() -> new NotificationException(NotificationException.Kind.NOT_FOUND, "Notification not found"));
      Notification reopened = current.reopenForRetry(now);
      if (!store.updateIfVersion(reopened, current.version())) {
        throw new NotificationException(NotificationException.Kind.CONFLICT, "Notification changed concurrently");
      }
      store.markDeadLetterReplayed(eventId, now);
      store.insertAudit(UUID.randomUUID(), current.id(), actor.value(), "REPLAY", now);
      writeEvent(reopened, NotificationEvent.RETRY_DUE, now);
      metrics.record("replay", "accepted");
      log.info("Replayed dead letter event={} notification={}", eventId, current.id());
      return new CommandResult(202, write(NotificationView.from(reopened)), false);
    }));
  }

  private CommandResult replayOrRun(
      OwnerId owner, String action, IdempotencyKey key, String hash, java.util.function.Supplier<CommandResult> work) {
    var existing = store.findIdempotency(owner, action, key.value());
    if (existing.isPresent()) {
      StoredResponse stored = existing.get();
      if (!stored.requestHash().equals(hash)) {
        metrics.record(action.toLowerCase(), "idempotency_conflict");
        throw new NotificationException(
            NotificationException.Kind.IDEMPOTENCY_CONFLICT, "Idempotency-Key was reused with a different payload");
      }
      metrics.record(action.toLowerCase(), "replay");
      return new CommandResult(stored.status(), stored.body(), true);
    }
    try {
      CommandResult result = work.get();
      store.saveIdempotency(owner, action, key.value(), new StoredResponse(hash, result.status(), result.body()), clock.instant());
      return result;
    } catch (NotificationException ex) {
      if (ex.kind() == NotificationException.Kind.CONFLICT
          || ex.kind() == NotificationException.Kind.ILLEGAL_TRANSITION
          || ex.kind() == NotificationException.Kind.NOT_FOUND
          || ex.kind() == NotificationException.Kind.FORBIDDEN
          || ex.kind() == NotificationException.Kind.OPTED_OUT
          || ex.kind() == NotificationException.Kind.INVALID_REQUEST) {
        String body = problemBody(ex);
        int status = statusOf(ex);
        store.saveIdempotency(owner, action, key.value(), new StoredResponse(hash, status, body), clock.instant());
        return new CommandResult(status, body, false);
      }
      throw ex;
    }
  }

  void writeEvent(Notification notification, String type, Instant now) {
    NotificationEvent event = new NotificationEvent(
        UUID.randomUUID(),
        type,
        NotificationEvent.VERSION,
        now,
        notification.correlationId(),
        notification.id(),
        notification.recipient().value(),
        notification.status().name());
    store.insertOutbox(event, write(event));
  }

  private String write(Object value) {
    try {
      return mapper.writeValueAsString(value);
    } catch (Exception ex) {
      throw new IllegalStateException("JSON serialization failed", ex);
    }
  }

  private String problemBody(NotificationException ex) {
    return "{\"detail\":\"" + ex.getMessage() + "\",\"status\":" + statusOf(ex) + "}";
  }

  public static int statusOf(NotificationException ex) {
    return switch (ex.kind()) {
      case INVALID_REQUEST -> 400;
      case NOT_FOUND -> 404;
      case FORBIDDEN -> 403;
      case CONFLICT, ILLEGAL_TRANSITION, IDEMPOTENCY_CONFLICT, OPTED_OUT -> 409;
    };
  }

  private static String correlationId() {
    String current = MDC.get("correlationId");
    return current == null || current.isBlank() ? UUID.randomUUID().toString() : current;
  }
}
