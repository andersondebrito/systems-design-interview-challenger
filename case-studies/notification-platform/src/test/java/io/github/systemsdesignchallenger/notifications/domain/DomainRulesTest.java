package io.github.systemsdesignchallenger.notifications.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DomainRulesTest {
  private static final Instant NOW = Instant.parse("2026-12-28T18:00:00Z");
  private static final OwnerId OWNER = OwnerId.parse("client-a");

  @Test
  void templatesRenderAndRejectMissingKeys() {
    Template template = Template.of("welcome", 1, Channel.EMAIL, "Hello {{name}}", "name");
    assertEquals("Hello Ada", template.render(new Payload(Map.of("name", "Ada"))));
    assertThrows(NotificationException.class, () -> template.render(new Payload(Map.of())));
    assertThrows(NotificationException.class, () -> Template.of("Welcome", 1, Channel.EMAIL, "x", "name"));
  }

  @Test
  void recipientsChannelsAndPayloadsAreValidated() {
    assertEquals(Channel.EMAIL, Channel.parse("EMAIL"));
    assertThrows(NotificationException.class, () -> Channel.parse("FAX"));
    assertTrue(Channel.EMAIL.supportsIdempotencyToken());
    assertFalse(Channel.SMS.supportsIdempotencyToken());
    Recipient.parse(Channel.EMAIL, "user-a@example.test");
    Recipient.parse(Channel.SMS, "+15551001");
    Recipient.parse(Channel.PUSH, "device-a");
    assertThrows(NotificationException.class, () -> Recipient.parse(Channel.EMAIL, "not-an-email"));
    assertThrows(NotificationException.class, () -> new Payload(Map.of("Name", "Ada")));
    assertThrows(NotificationException.class, () -> OwnerId.parse("Client A"));
    assertThrows(NotificationException.class, () -> IdempotencyKey.parse("short"));
    IdempotencyKey.parse("notify-key-1");
    String hash = RequestFingerprint.of("CREATE", "welcome");
    assertEquals(hash, RequestFingerprint.of("CREATE", "welcome"));
    assertTrue(hash.matches("^[0-9a-f]{64}$"));
  }

  @Test
  void optOutAndStateMachineAreEnforced() {
    new Preference("user-a@example.test", Channel.EMAIL, true).requireConsent();
    assertThrows(NotificationException.class,
        () -> new Preference("optout@example.test", Channel.EMAIL, false).requireConsent());
    Template template = Template.of("welcome", 1, Channel.EMAIL, "Hello {{name}}", "name");
    Notification pending = Notification.accept(
        UUID.randomUUID(), OWNER, template, Recipient.parse(Channel.EMAIL, "user-a@example.test"),
        new Payload(Map.of("name", "Ada")), "corr-1", NOW);
    assertEquals(NotificationStatus.PENDING, pending.status());
    Notification processing = pending.markProcessing(NOW);
    Notification sent = processing.markSent(NOW.plusSeconds(1));
    assertEquals(NotificationStatus.SENT, sent.status());
    assertTrue(sent.status().terminal());
    assertThrows(NotificationException.class, () -> sent.markProcessing(NOW));
    Notification retry = processing.scheduleRetry(NOW, NOW.plusSeconds(2), "transient");
    assertEquals(NotificationStatus.RETRY_SCHEDULED, retry.status());
    Notification failed = processing.markFailed(NOW, "permanent");
    assertEquals(NotificationStatus.PENDING, failed.reopenForRetry(NOW.plusSeconds(3)).status());
    Notification unknown = processing.markUnknown(NOW, "ambiguous");
    assertEquals(NotificationStatus.UNKNOWN, unknown.status());
    assertThrows(NotificationException.class, () -> unknown.reopenForRetry(NOW));
    assertTrue(pending.ownedBy(OWNER));
    assertFalse(pending.ownedBy(OwnerId.parse("client-b")));
    assertEquals(pending.id().toString(), pending.deliveryToken());
  }

  @Test
  void retryPolicyUsesTheClockAndAttemptBudget() {
    RetryPolicy policy = new RetryPolicy(3, Duration.ofSeconds(2), 0);
    UUID id = UUID.fromString("11111111-1111-1111-1111-111111111111");
    assertEquals(NOW.plusSeconds(2), policy.nextRetryAt(NOW, 1, id));
    assertEquals(NOW.plusSeconds(4), policy.nextRetryAt(NOW, 2, id));
    assertFalse(policy.exhausted(2));
    assertTrue(policy.exhausted(3));
    assertThrows(NotificationException.class, () -> new RetryPolicy(0, Duration.ofSeconds(2), 0));
    NotificationEvent event = new NotificationEvent(
        UUID.randomUUID(), NotificationEvent.ACCEPTED, 1, NOW, "corr-1", id, "user-a@example.test", "PENDING");
    assertEquals(NotificationEvent.ACCEPTED, event.eventType());
    assertThrows(NotificationException.class, () -> new NotificationEvent(
        null, NotificationEvent.ACCEPTED, 1, NOW, "corr-1", id, "user-a@example.test", "PENDING"));
    assertEquals(NotificationException.Kind.OPTED_OUT,
        new NotificationException(NotificationException.Kind.OPTED_OUT, "opted out").kind());
    assertTrue(NotificationStatus.PENDING.deliverable());
    assertEquals(ProviderOutcome.ACCEPTED, ProviderOutcome.valueOf("ACCEPTED"));
  }
}
