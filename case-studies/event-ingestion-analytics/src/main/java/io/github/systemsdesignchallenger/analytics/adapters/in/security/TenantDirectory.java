package io.github.systemsdesignchallenger.analytics.adapters.in.security;

import io.github.systemsdesignchallenger.analytics.config.AppProperties;
import io.github.systemsdesignchallenger.analytics.domain.AnalyticsException;
import io.github.systemsdesignchallenger.analytics.domain.TenantId;
import org.springframework.stereotype.Component;

@Component
public class TenantDirectory {
  private final AppProperties properties;

  public TenantDirectory(AppProperties properties) {
    this.properties = properties;
  }

  public TenantId tenantOf(String username) {
    return properties.clients().stream()
        .filter(client -> client.username().equals(username))
        .findFirst()
        .map(client -> TenantId.parse(client.tenant()))
        .orElseThrow(() -> new AnalyticsException(AnalyticsException.Kind.FORBIDDEN, "Unknown principal"));
  }
}
