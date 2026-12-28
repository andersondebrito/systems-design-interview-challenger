package io.github.systemsdesignchallenger.notifications.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.systemsdesignchallenger.notifications.adapters.out.provider.FakeChannelProvider;
import io.github.systemsdesignchallenger.notifications.domain.Channel;
import io.github.systemsdesignchallenger.notifications.domain.ProviderOutcome;
import io.github.systemsdesignchallenger.notifications.domain.RetryPolicy;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class FakeProviderAndRetryTest {
  @Test
  void fakeProviderHonorsIdempotencyAndRecordsTimeoutAfterAccept() {
    FakeChannelProvider provider = new FakeChannelProvider();
    assertEquals(ProviderOutcome.ACCEPTED,
        provider.send(Channel.EMAIL, "user-a@example.test", "Hello Ada", "token-1"));
    assertEquals(ProviderOutcome.ACCEPTED,
        provider.send(Channel.EMAIL, "user-a@example.test", "Hello Ada", "token-1"));
    assertEquals(1, provider.deliveryCount("user-a@example.test"));

    assertEquals(ProviderOutcome.TIMEOUT_AFTER_ACCEPT,
        provider.send(Channel.EMAIL, "timeout@example.test", "Hello Ada", "token-2"));
    assertEquals(ProviderOutcome.ACCEPTED,
        provider.send(Channel.EMAIL, "timeout@example.test", "Hello Ada", "token-2"));
    assertEquals(1, provider.deliveryCount("timeout@example.test"));

    assertEquals(ProviderOutcome.TIMEOUT_AFTER_ACCEPT,
        provider.send(Channel.SMS, "+15551999", "Hello Ada", "token-3"));
    assertEquals(ProviderOutcome.TIMEOUT_AFTER_ACCEPT,
        provider.send(Channel.SMS, "+15551999", "Hello Ada", "token-3"));
    assertEquals(2, provider.deliveryCount("+15551999"));
    assertEquals(ProviderOutcome.TRANSIENT,
        provider.send(Channel.EMAIL, "transient@example.test", "Hello Ada", "token-4"));
    assertEquals(ProviderOutcome.PERMANENT,
        provider.send(Channel.EMAIL, "permanent@example.test", "Hello Ada", "token-5"));
    provider.reset();
    assertEquals(0, provider.deliveryCount("user-a@example.test"));
  }

  @Test
  void retryJitterIsDeterministicForTheSameNotification() {
    RetryPolicy policy = new RetryPolicy(3, Duration.ofSeconds(2), 1000);
    UUID id = UUID.fromString("22222222-2222-2222-2222-222222222222");
    Instant now = Instant.parse("2026-12-28T18:00:00Z");
    Instant first = policy.nextRetryAt(now, 1, id);
    Instant second = policy.nextRetryAt(now, 1, id);
    assertEquals(first, second);
    assertTrue(!first.isBefore(now.plusSeconds(2)));
    assertTrue(first.isBefore(now.plusSeconds(3)));
  }
}
