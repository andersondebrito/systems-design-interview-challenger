package io.github.systemsdesignchallenger.rag.adapters.in.security;

import io.github.systemsdesignchallenger.rag.config.AppProperties;
import io.github.systemsdesignchallenger.rag.domain.RagException;
import io.github.systemsdesignchallenger.rag.domain.TenantId;
import org.springframework.stereotype.Component;

@Component
public class TenantDirectory {
  private final AppProperties properties;

  public TenantDirectory(AppProperties properties) {
    this.properties = properties;
  }

  public AppProperties.Client client(String username) {
    return properties.clients().stream()
        .filter(client -> client.username().equals(username))
        .findFirst()
        .orElseThrow(() -> new RagException(RagException.Kind.FORBIDDEN, "Unknown principal"));
  }

  public TenantId tenantOf(String username) {
    return TenantId.parse(client(username).tenant());
  }

  public String roleOf(String username) {
    return client(username).role();
  }
}
