package io.github.systemsdesignchallenger.payment.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class DomainRulesTest {
  @Test
  void moneyAndCurrencyRejectInvalidSyntheticValues() {
    assertEquals(250, Money.ofMinor(250).minorUnits());
    assertThrows(PaymentException.class, () -> Money.ofMinor(0));
    assertThrows(PaymentException.class, () -> Money.ofMinor(1_000_001));
    assertEquals("USD", CurrencyCode.usd().value());
    assertThrows(PaymentException.class, () -> new CurrencyCode("EUR"));
    assertThrows(PaymentException.class, () -> OwnerId.parse("Merchant"));
    assertThrows(PaymentException.class, () -> IdempotencyKey.parse("short"));
  }

  @Test
  void lifecycleBlocksCaptureBeforeAuthorizationAndOverRefund() {
    PaymentLifecycle.require(PaymentStatus.CREATED, PaymentStatus.AUTH_PENDING);
    PaymentLifecycle.require(PaymentStatus.AUTH_PENDING, PaymentStatus.UNKNOWN);
    PaymentLifecycle.require(PaymentStatus.UNKNOWN, PaymentStatus.AUTHORIZED);
    PaymentLifecycle.requireCaptureAllowed(PaymentStatus.AUTHORIZED);
    assertThrows(PaymentException.class, () -> PaymentLifecycle.requireCaptureAllowed(PaymentStatus.AUTH_PENDING));
    PaymentLifecycle.requireRefundAllowed(PaymentStatus.CAPTURED, 1000, 400, 600);
    assertThrows(
        PaymentException.class, () -> PaymentLifecycle.requireRefundAllowed(PaymentStatus.CAPTURED, 1000, 400, 601));
    assertThrows(
        PaymentException.class, () -> PaymentLifecycle.requireRefundAllowed(PaymentStatus.AUTHORIZED, 0, 0, 100));
    assertFalse(PaymentLifecycle.canApply(PaymentStatus.CAPTURED, PaymentStatus.AUTHORIZED));
    assertTrue(PaymentLifecycle.canApply(PaymentStatus.UNKNOWN, PaymentStatus.AUTHORIZED));
    assertTrue(PaymentStatus.DECLINED.terminal());
  }

  @Test
  void webhookSignatureUsesConstantTimeCompareAndReplayTolerance() {
    Instant now = Instant.parse("2026-12-29T12:00:00Z");
    String timestamp = Long.toString(now.getEpochSecond());
    String body = "{\"callbackId\":\"11111111-1111-1111-1111-111111111111\"}";
    String signature = WebhookSignature.sign("test-webhook-secret", timestamp, body);
    WebhookSignature.verify("test-webhook-secret", timestamp, signature, body, now, Duration.ofMinutes(5));
    assertThrows(
        PaymentException.class,
        () -> WebhookSignature.verify("test-webhook-secret", timestamp, "00" + signature.substring(2), body, now, Duration.ofMinutes(5)));
    assertThrows(
        PaymentException.class,
        () -> WebhookSignature.verify(
            "test-webhook-secret",
            Long.toString(now.minus(Duration.ofMinutes(6)).getEpochSecond()),
            WebhookSignature.sign(
                "test-webhook-secret", Long.toString(now.minus(Duration.ofMinutes(6)).getEpochSecond()), body),
            body,
            now,
            Duration.ofMinutes(5)));
    assertEquals(64, RequestFingerprint.of("CREATE\nUSD\n250").length());
  }
}
