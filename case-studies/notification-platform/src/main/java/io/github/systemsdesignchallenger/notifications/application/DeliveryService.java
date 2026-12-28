package io.github.systemsdesignchallenger.notifications.application;

import io.github.systemsdesignchallenger.notifications.domain.Notification;
import io.github.systemsdesignchallenger.notifications.domain.NotificationEvent;
import io.github.systemsdesignchallenger.notifications.domain.NotificationException;
import io.github.systemsdesignchallenger.notifications.domain.NotificationStatus;
import io.github.systemsdesignchallenger.notifications.domain.Preference;
import io.github.systemsdesignchallenger.notifications.domain.ProviderOutcome;
import io.github.systemsdesignchallenger.notifications.domain.RetryPolicy;
import io.github.systemsdesignchallenger.notifications.domain.Template;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

public final class DeliveryService {
  private static final Logger log = LoggerFactory.getLogger(DeliveryService.class);

  private final NotificationStore store;
  private final UnitOfWork unitOfWork;
  private final ChannelProvider provider;
  private final Clock clock;
  private final RetryPolicy retryPolicy;
  private final Duration providerTimeout;
  private final ObjectMapper mapper;
  private final NotificationMetrics metrics;

  public DeliveryService(
      NotificationStore store,
      UnitOfWork unitOfWork,
      ChannelProvider provider,
      Clock clock,
      RetryPolicy retryPolicy,
      Duration providerTimeout,
      ObjectMapper mapper,
      NotificationMetrics metrics) {
    this.store = store;
    this.unitOfWork = unitOfWork;
    this.provider = provider;
    this.clock = clock;
    this.retryPolicy = retryPolicy;
    this.providerTimeout = providerTimeout;
    this.mapper = mapper;
    this.metrics = metrics;
  }

  public boolean apply(String payload) {
    NotificationEvent event = read(payload);
    if (NotificationEvent.ACCEPTED.equals(event.eventType()) || NotificationEvent.RETRY_DUE.equals(event.eventType())) {
      deliver(event.notificationId());
    }
    boolean first = unitOfWork.call(() -> store.insertInbox(event.eventId(), clock.instant()));
    if (!first) {
      metrics.record("consume", "duplicate");
      return false;
    }
    return true;
  }

  public void deliver(UUID notificationId) {
    Instant now = clock.instant();
    Notification claimed = unitOfWork.call(() -> {
      Notification current = store.lock(notificationId)
          .orElseThrow(() -> new NotificationException(NotificationException.Kind.NOT_FOUND, "Notification not found"));
      if (current.status().terminal()) {
        return current;
      }
      if (current.status() == NotificationStatus.PROCESSING) {
        return current;
      }
      Notification processing = current.markProcessing(now);
      if (!store.updateIfVersion(processing, current.version())) {
        throw new NotificationException(NotificationException.Kind.CONFLICT, "Notification changed concurrently");
      }
      return processing;
    });
    if (claimed.status() != NotificationStatus.PROCESSING) {
      return;
    }
    complete(claimed);
  }

  public int recoverStale(int batchSize) {
    Instant staleBefore = clock.instant().minus(providerTimeout);
    var claimed = unitOfWork.call(() -> store.claimStaleProcessing(staleBefore, batchSize));
    int recovered = 0;
    for (Notification notification : claimed) {
      complete(notification);
      recovered++;
    }
    return recovered;
  }

  private void complete(Notification processing) {
    Instant now = clock.instant();
    Template template = store.findTemplate(processing.templateId(), processing.templateVersion(), processing.channel())
        .orElseThrow(() -> new NotificationException(NotificationException.Kind.INVALID_REQUEST, "Template is invalid"));
    Preference preference = store.findPreference(processing.recipient().value(), processing.channel())
        .orElse(new Preference(processing.recipient().value(), processing.channel(), false));
    if (!preference.optedIn()) {
      finish(processing, processing.markFailed(now, "opted out"), ProviderOutcome.PERMANENT, "opted out");
      return;
    }
    String rendered = template.render(processing.payload());
    ProviderOutcome outcome = provider.send(
        processing.channel(), processing.recipient().value(), rendered, processing.deliveryToken());
    switch (outcome) {
      case ACCEPTED -> finish(processing, processing.markSent(now), outcome, null);
      case PERMANENT -> finish(processing, processing.markFailed(now, "permanent provider failure"), outcome, "permanent");
      case TRANSIENT -> retryOrFail(processing, now, outcome, "transient provider failure");
      case TIMEOUT_AFTER_ACCEPT -> {
        if (provider.supportsIdempotency(processing.channel())) {
          retryOrFail(processing, now, outcome, "provider timeout after accept");
        } else {
          finish(processing, processing.markUnknown(now, "ambiguous provider timeout"), outcome, "ambiguous timeout");
        }
      }
    }
  }

  private void retryOrFail(Notification processing, Instant now, ProviderOutcome outcome, String error) {
    int nextAttempt = processing.attemptCount() + 1;
    if (retryPolicy.exhausted(nextAttempt)) {
      finish(processing, processing.markFailed(now, error), outcome, error);
      return;
    }
    Instant retryAt = retryPolicy.nextRetryAt(now, nextAttempt, processing.id());
    finish(processing, processing.scheduleRetry(now, retryAt, error), outcome, error);
  }

  private void finish(Notification processing, Notification next, ProviderOutcome outcome, String deadReason) {
    unitOfWork.call(() -> {
      if (!store.updateIfVersion(next, processing.version())) {
        throw new NotificationException(NotificationException.Kind.CONFLICT, "Notification changed concurrently");
      }
      store.insertAttempt(next.id(), next.attemptCount(), outcome, next.deliveryToken(), clock.instant());
      String eventType = switch (next.status()) {
        case SENT -> NotificationEvent.SENT;
        case FAILED -> NotificationEvent.FAILED;
        case UNKNOWN -> NotificationEvent.UNKNOWN;
        default -> NotificationEvent.RETRY_SCHEDULED;
      };
      NotificationEvent event = new NotificationEvent(
          UUID.randomUUID(),
          eventType,
          NotificationEvent.VERSION,
          clock.instant(),
          next.correlationId(),
          next.id(),
          next.recipient().value(),
          next.status().name());
      String payload = write(event);
      store.insertOutbox(event, payload);
      if (next.status() == NotificationStatus.FAILED || next.status() == NotificationStatus.UNKNOWN) {
        store.insertDeadLetter(event.eventId(), next.id(), deadReason == null ? next.status().name() : deadReason, payload, clock.instant());
      }
      metrics.record("deliver", next.status().name().toLowerCase());
      log.info("Delivery finished id={} status={}", next.id(), next.status());
      return null;
    });
  }

  private NotificationEvent read(String payload) {
    try {
      JsonNode node = mapper.readTree(payload);
      return new NotificationEvent(
          UUID.fromString(node.get("eventId").asText()),
          node.get("eventType").asText(),
          node.get("eventVersion").asInt(),
          Instant.parse(node.get("occurredAt").asText()),
          node.get("correlationId").asText(),
          UUID.fromString(node.get("notificationId").asText()),
          node.get("recipient").asText(),
          node.get("status").asText());
    } catch (RuntimeException ex) {
      throw new NotificationException(NotificationException.Kind.INVALID_REQUEST, "Event is invalid");
    }
  }

  private String write(Object value) {
    try {
      return mapper.writeValueAsString(value);
    } catch (Exception ex) {
      throw new IllegalStateException("JSON serialization failed", ex);
    }
  }
}
