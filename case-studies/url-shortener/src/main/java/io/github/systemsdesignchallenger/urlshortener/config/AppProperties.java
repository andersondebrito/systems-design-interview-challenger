package io.github.systemsdesignchallenger.urlshortener.config;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public record AppProperties(
    String publicBaseUrl,
    int codeLength,
    int codeRetries,
    Duration cacheMaxTtl,
    Duration negativeCacheTtl,
    int maxBodyBytes,
    RateLimit rateLimit,
    List<Owner> owners) {

  public AppProperties {
    if (publicBaseUrl == null || publicBaseUrl.isBlank()) {
      throw new IllegalStateException("app.public-base-url is required");
    }
    if (codeLength < 6 || codeLength > 16 || codeRetries < 1 || codeRetries > 10) {
      throw new IllegalStateException("Code generation bounds are invalid");
    }
    if (cacheMaxTtl == null || negativeCacheTtl == null || maxBodyBytes < 256) {
      throw new IllegalStateException("Cache or body bounds are invalid");
    }
    if (rateLimit == null || owners == null || owners.isEmpty()) {
      throw new IllegalStateException("Rate limit and synthetic owners are required");
    }
    for (Owner owner : owners) {
      if (owner.username() == null || owner.password() == null || owner.password().isBlank()) {
        throw new IllegalStateException("Each synthetic owner needs a username and a non-blank password from the environment");
      }
    }
  }

  public record RateLimit(int capacity, double refillPerSecond, int maxOwners) {}

  public record Owner(String username, String password) {}
}
