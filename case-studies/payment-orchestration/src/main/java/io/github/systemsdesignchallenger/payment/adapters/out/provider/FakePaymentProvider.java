package io.github.systemsdesignchallenger.payment.adapters.out.provider;

import io.github.systemsdesignchallenger.payment.application.ProviderSwitch;
import io.github.systemsdesignchallenger.payment.application.port.PaymentProvider;
import io.github.systemsdesignchallenger.payment.application.port.UnitOfWork;
import io.github.systemsdesignchallenger.payment.domain.ProviderOutcome;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

public final class FakePaymentProvider implements PaymentProvider {
  private final JdbcClient jdbc;
  private final UnitOfWork unitOfWork;
  private final Clock clock;
  private final ProviderSwitch providerSwitch;

  public FakePaymentProvider(
      JdbcClient jdbc, UnitOfWork unitOfWork, Clock clock, ProviderSwitch providerSwitch) {
    this.jdbc = jdbc;
    this.unitOfWork = unitOfWork;
    this.clock = clock;
    this.providerSwitch = providerSwitch;
  }

  @Override
  public Result authorize(UUID paymentId, String providerKey, long amountMinor) {
    return apply(paymentId, providerKey, "AUTHORIZE", amountMinor, ProviderOutcome.AUTHORIZED);
  }

  @Override
  public Result capture(UUID paymentId, String providerKey, long amountMinor) {
    return apply(paymentId, providerKey, "CAPTURE", amountMinor, ProviderOutcome.CAPTURED);
  }

  @Override
  public Result refund(UUID paymentId, String providerKey, long amountMinor) {
    return apply(paymentId, providerKey, "REFUND", amountMinor, ProviderOutcome.REFUNDED);
  }

  @Override
  public Result status(UUID paymentId, String providerKey) {
    return jdbc.sql("SELECT status FROM provider_operations WHERE provider_key = :key")
        .param("key", providerKey)
        .query(String.class)
        .optional()
        .map(status -> new Result(ProviderOutcome.valueOf(status), true))
        .orElse(new Result(ProviderOutcome.MISSING, false));
  }

  @Override
  public int effectCount() {
    return jdbc.sql("SELECT count(*) FROM provider_operations").query(Integer.class).single();
  }

  private Result apply(
      UUID paymentId, String providerKey, String action, long amountMinor, ProviderOutcome success) {
    ProviderSwitch.Mode mode = providerSwitch.consume();
    ProviderOutcome stored = unitOfWork.call(() -> upsert(paymentId, providerKey, action, amountMinor, mode, success));
    if (mode == ProviderSwitch.Mode.TIMEOUT_AFTER_ACCEPT && stored != ProviderOutcome.DECLINED) {
      return new Result(ProviderOutcome.UNKNOWN, true);
    }
    return new Result(stored, stored != ProviderOutcome.DECLINED);
  }

  private ProviderOutcome upsert(
      UUID paymentId,
      String providerKey,
      String action,
      long amountMinor,
      ProviderSwitch.Mode mode,
      ProviderOutcome success) {
    Optional<String> existing = lock(providerKey);
    if (existing.isPresent()) {
      return ProviderOutcome.valueOf(existing.get());
    }
    ProviderOutcome outcome = mode == ProviderSwitch.Mode.DECLINE ? ProviderOutcome.DECLINED : success;
    Timestamp now = Timestamp.from(clock.instant());
    int inserted = jdbc.sql("""
            INSERT INTO provider_operations
              (provider_key, payment_id, action, amount_minor, status, created_at, updated_at)
            VALUES
              (:key, :paymentId, :action, :amount, :status, :now, :now)
            ON CONFLICT (provider_key) DO NOTHING
            """)
        .param("key", providerKey)
        .param("paymentId", paymentId)
        .param("action", action)
        .param("amount", amountMinor)
        .param("status", outcome.name())
        .param("now", now)
        .update();
    if (inserted == 1) {
      return outcome;
    }
    return ProviderOutcome.valueOf(lock(providerKey).orElseThrow());
  }

  private Optional<String> lock(String providerKey) {
    return jdbc.sql("SELECT status FROM provider_operations WHERE provider_key = :key FOR UPDATE")
        .param("key", providerKey)
        .query(String.class)
        .optional();
  }
}
