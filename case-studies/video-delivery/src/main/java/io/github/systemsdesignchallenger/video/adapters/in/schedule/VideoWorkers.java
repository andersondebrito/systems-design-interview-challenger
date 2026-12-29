package io.github.systemsdesignchallenger.video.adapters.in.schedule;

import io.github.systemsdesignchallenger.video.application.ObjectStore;
import io.github.systemsdesignchallenger.video.application.OutboxRelay;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "app.workers", name = "enabled", havingValue = "true", matchIfMissing = true)
public class VideoWorkers {
  private static final Logger log = LoggerFactory.getLogger(VideoWorkers.class);

  private final OutboxRelay relay;
  private final ObjectStore objects;

  public VideoWorkers(OutboxRelay relay, ObjectStore objects) {
    this.relay = relay;
    this.objects = objects;
  }

  @Scheduled(fixedDelayString = "${app.workers.relay-delay-ms:400}")
  public void publishOutbox() {
    try {
      objects.ensureBucket();
      relay.publishBatch();
    } catch (RuntimeException ex) {
      log.warn("Outbox relay skipped because a dependency was unavailable");
    }
  }
}
