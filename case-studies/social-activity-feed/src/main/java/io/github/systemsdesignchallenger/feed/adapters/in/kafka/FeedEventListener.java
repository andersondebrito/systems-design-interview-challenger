package io.github.systemsdesignchallenger.feed.adapters.in.kafka;

import io.github.systemsdesignchallenger.feed.application.FanoutService;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class FeedEventListener {
  private final FanoutService fanout;

  public FeedEventListener(FanoutService fanout) {
    this.fanout = fanout;
  }

  @KafkaListener(topics = "${app.kafka.topic}", groupId = "${app.kafka.group}")
  public void onEvent(String payload) {
    fanout.apply(payload);
  }
}
