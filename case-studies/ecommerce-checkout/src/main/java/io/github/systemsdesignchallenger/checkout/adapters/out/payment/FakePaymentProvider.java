package io.github.systemsdesignchallenger.checkout.adapters.out.payment;

import io.github.systemsdesignchallenger.checkout.application.PaymentPort;
import io.github.systemsdesignchallenger.checkout.application.PaymentSwitch;
import io.github.systemsdesignchallenger.checkout.application.UnitOfWork;
import io.github.systemsdesignchallenger.checkout.domain.PaymentOutcome;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

public final class FakePaymentProvider implements PaymentPort {
  private final JdbcClient jdbc;
  private final UnitOfWork unitOfWork;
  private final Clock clock;
  private final PaymentSwitch paymentSwitch;

  public FakePaymentProvider(
      JdbcClient jdbc, UnitOfWork unitOfWork, Clock clock, PaymentSwitch paymentSwitch) {
    this.jdbc = jdbc;
    this.unitOfWork = unitOfWork;
    this.clock = clock;
    this.paymentSwitch = paymentSwitch;
  }

  @Override
  public PaymentOutcome charge(UUID intentId, UUID checkoutId, long amountMinor) {
    PaymentSwitch.Mode mode = paymentSwitch.consume();
    PaymentOutcome stored = unitOfWork.call(() -> upsertCharge(intentId, checkoutId, amountMinor, mode));
    if (mode == PaymentSwitch.Mode.TIMEOUT_AFTER_ACCEPT && stored == PaymentOutcome.CAPTURED) {
      return PaymentOutcome.AMBIGUOUS;
    }
    return stored;
  }

  @Override
  public PaymentOutcome voidPayment(UUID intentId) {
    return unitOfWork.call(() -> {
      Optional<String> status = lock(intentId);
      if (status.isEmpty()) {
        return PaymentOutcome.MISSING;
      }
      if ("VOIDED".equals(status.get()) || "DECLINED".equals(status.get())) {
        return PaymentOutcome.valueOf(status.get());
      }
      jdbc.sql("""
              UPDATE payment.intents
              SET status = 'VOIDED', updated_at = :now
              WHERE intent_id = :id AND status = 'CAPTURED'
              """)
          .param("now", Timestamp.from(clock.instant()))
          .param("id", intentId)
          .update();
      return PaymentOutcome.VOIDED;
    });
  }

  @Override
  public PaymentOutcome lookup(UUID intentId) {
    return jdbc.sql("SELECT status FROM payment.intents WHERE intent_id = :id")
        .param("id", intentId)
        .query(String.class)
        .optional()
        .map(PaymentOutcome::valueOf)
        .orElse(PaymentOutcome.MISSING);
  }

  @Override
  public int captureCount() {
    return jdbc.sql("SELECT count(*) FROM payment.intents WHERE status = 'CAPTURED'")
        .query(Integer.class)
        .single();
  }

  private PaymentOutcome upsertCharge(
      UUID intentId, UUID checkoutId, long amountMinor, PaymentSwitch.Mode mode) {
    Optional<String> existing = lock(intentId);
    if (existing.isPresent()) {
      return PaymentOutcome.valueOf(existing.get());
    }
    String status = mode == PaymentSwitch.Mode.DECLINE ? "DECLINED" : "CAPTURED";
    Timestamp now = Timestamp.from(clock.instant());
    int inserted = jdbc.sql("""
            INSERT INTO payment.intents (intent_id, checkout_id, amount_minor, status, created_at, updated_at)
            VALUES (:id, :checkoutId, :amount, :status, :now, :now)
            ON CONFLICT (intent_id) DO NOTHING
            """)
        .param("id", intentId)
        .param("checkoutId", checkoutId)
        .param("amount", amountMinor)
        .param("status", status)
        .param("now", now)
        .update();
    if (inserted == 1) {
      return PaymentOutcome.valueOf(status);
    }
    return PaymentOutcome.valueOf(lock(intentId).orElseThrow());
  }

  private Optional<String> lock(UUID intentId) {
    return jdbc.sql("SELECT status FROM payment.intents WHERE intent_id = :id FOR UPDATE")
        .param("id", intentId)
        .query(String.class)
        .optional();
  }
}
