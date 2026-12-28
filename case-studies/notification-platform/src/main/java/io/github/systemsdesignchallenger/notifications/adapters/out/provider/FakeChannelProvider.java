package io.github.systemsdesignchallenger.notifications.adapters.out.provider;

import io.github.systemsdesignchallenger.notifications.application.ChannelProvider;
import io.github.systemsdesignchallenger.notifications.domain.Channel;
import io.github.systemsdesignchallenger.notifications.domain.ProviderOutcome;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

public final class FakeChannelProvider implements ChannelProvider {
  private final Map<String, ProviderOutcome> tokens = new ConcurrentHashMap<>();
  private final Map<String, AtomicInteger> deliveries = new ConcurrentHashMap<>();

  @Override
  public ProviderOutcome send(Channel channel, String recipient, String rendered, String idempotencyToken) {
    if (supportsIdempotency(channel) && tokens.containsKey(idempotencyToken)) {
      return tokens.get(idempotencyToken);
    }
    ProviderOutcome outcome = outcomeFor(recipient);
    if (outcome == ProviderOutcome.ACCEPTED || outcome == ProviderOutcome.TIMEOUT_AFTER_ACCEPT) {
      deliveries.computeIfAbsent(recipient, key -> new AtomicInteger()).incrementAndGet();
    }
    if (supportsIdempotency(channel)) {
      tokens.put(idempotencyToken, outcome == ProviderOutcome.TIMEOUT_AFTER_ACCEPT
          ? ProviderOutcome.ACCEPTED
          : outcome);
    }
    return outcome;
  }

  @Override
  public boolean supportsIdempotency(Channel channel) {
    return channel.supportsIdempotencyToken();
  }

  @Override
  public int deliveryCount(String recipient) {
    AtomicInteger count = deliveries.get(recipient);
    return count == null ? 0 : count.get();
  }

  @Override
  public void reset() {
    tokens.clear();
    deliveries.clear();
  }

  private static ProviderOutcome outcomeFor(String recipient) {
    if (recipient.startsWith("transient") || recipient.equals("+15551002")) {
      return ProviderOutcome.TRANSIENT;
    }
    if (recipient.startsWith("permanent")) {
      return ProviderOutcome.PERMANENT;
    }
    if (recipient.startsWith("timeout") || recipient.equals("+15551999") || recipient.equals("device-timeout")) {
      return ProviderOutcome.TIMEOUT_AFTER_ACCEPT;
    }
    return ProviderOutcome.ACCEPTED;
  }
}
