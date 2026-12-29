package io.github.systemsdesignchallenger.video.config;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public record AppProperties(
    Workers workers, Retry retry, Upload upload, Playback playback, S3 s3, List<Client> clients) {

  public AppProperties {
    if (workers == null || workers.batchSize() < 1 || workers.batchSize() > 100) {
      throw new IllegalStateException("Worker batch size must be between 1 and 100");
    }
    if (retry == null || retry.maxAttempts() < 1 || retry.maxAttempts() > 8) {
      throw new IllegalStateException("Retry policy is required");
    }
    if (upload == null || upload.maxBytes() < 1 || upload.sessionTtl() == null || upload.putTtl() == null) {
      throw new IllegalStateException("Upload bounds are required");
    }
    if (playback == null || playback.ttl() == null || playback.ttl().isZero() || playback.ttl().isNegative()) {
      throw new IllegalStateException("Playback TTL is required");
    }
    if (s3 == null || blank(s3.endpoint()) || blank(s3.accessKey()) || blank(s3.secretKey())
        || blank(s3.bucket()) || blank(s3.region())) {
      throw new IllegalStateException("S3 endpoint, credentials, bucket, and region are required");
    }
    if (clients == null || clients.isEmpty()) {
      throw new IllegalStateException("Synthetic clients are required");
    }
    for (Client client : clients) {
      if (blank(client.username()) || blank(client.password()) || blank(client.role())) {
        throw new IllegalStateException("Each synthetic client needs a username, role, and a non-blank password");
      }
    }
  }

  private static boolean blank(String value) {
    return value == null || value.isBlank();
  }

  public record Workers(boolean enabled, int batchSize) {}

  public record Retry(int maxAttempts) {}

  public record Upload(int maxBytes, Duration sessionTtl, Duration putTtl) {}

  public record Playback(Duration ttl) {}

  public record S3(String endpoint, String accessKey, String secretKey, String bucket, String region) {}

  public record Client(String username, String password, String role) {}
}
