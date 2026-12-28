package io.github.systemsdesignchallenger.scheduler.config;

import io.github.systemsdesignchallenger.scheduler.domain.WorkerId;
import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public record AppProperties(Worker worker, Retry retry, List<Client> clients) {

  public AppProperties {
    if (worker == null) {
      throw new IllegalStateException("Worker configuration is required");
    }
    WorkerId.parse(worker.id());
    if (worker.poolLimit() < 1 || worker.poolLimit() > 32) {
      throw new IllegalStateException("Worker pool limit must be between 1 and 32");
    }
    if (worker.batchSize() < 1 || worker.batchSize() > 100) {
      throw new IllegalStateException("Worker batch size must be between 1 and 100");
    }
    if (worker.leaseDuration() == null || worker.leaseDuration().isZero() || worker.leaseDuration().isNegative()) {
      throw new IllegalStateException("Lease duration is required");
    }
    if (retry == null || retry.maxAttempts() < 1 || retry.baseDelay() == null || retry.jitterBoundMs() < 0) {
      throw new IllegalStateException("Retry policy is required");
    }
    if (clients == null || clients.isEmpty()) {
      throw new IllegalStateException("Synthetic clients are required");
    }
    for (Client client : clients) {
      if (client.username() == null || client.password() == null || client.password().isBlank()
          || client.role() == null || client.role().isBlank()) {
        throw new IllegalStateException("Each synthetic client needs a username, role, and a non-blank password");
      }
    }
  }

  public record Worker(String id, boolean enabled, int poolLimit, int batchSize, long pollDelayMs, Duration leaseDuration) {}

  public record Retry(int maxAttempts, Duration baseDelay, int jitterBoundMs) {}

  public record Client(String username, String password, String role) {}
}
