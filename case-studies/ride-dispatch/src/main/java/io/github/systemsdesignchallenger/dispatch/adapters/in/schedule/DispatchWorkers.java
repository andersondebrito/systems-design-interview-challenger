package io.github.systemsdesignchallenger.dispatch.adapters.in.schedule;

import io.github.systemsdesignchallenger.dispatch.application.DispatchService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "app.workers", name = "enabled", havingValue = "true", matchIfMissing = true)
public class DispatchWorkers {
  private final DispatchService dispatch;

  public DispatchWorkers(DispatchService dispatch) {
    this.dispatch = dispatch;
  }

  @Scheduled(fixedDelayString = "${app.workers.cleanup-delay-ms:500}")
  public void cleanup() {
    dispatch.cleanup();
  }
}
