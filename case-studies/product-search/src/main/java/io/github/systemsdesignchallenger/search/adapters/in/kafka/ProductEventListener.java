package io.github.systemsdesignchallenger.search.adapters.in.kafka;

import io.github.systemsdesignchallenger.search.application.IndexerService;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class ProductEventListener {
  private final IndexerService indexer;

  public ProductEventListener(IndexerService indexer) {
    this.indexer = indexer;
  }

  @KafkaListener(topics = "${app.kafka.topic}", groupId = "${app.kafka.group}")
  public void onEvent(String payload) {
    indexer.apply(payload);
  }
}
