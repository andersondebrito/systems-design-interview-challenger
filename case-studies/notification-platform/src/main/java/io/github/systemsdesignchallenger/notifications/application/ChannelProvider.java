package io.github.systemsdesignchallenger.notifications.application;

import io.github.systemsdesignchallenger.notifications.domain.Channel;
import io.github.systemsdesignchallenger.notifications.domain.ProviderOutcome;

public interface ChannelProvider {
  ProviderOutcome send(Channel channel, String recipient, String rendered, String idempotencyToken);

  boolean supportsIdempotency(Channel channel);

  int deliveryCount(String recipient);

  void reset();
}
