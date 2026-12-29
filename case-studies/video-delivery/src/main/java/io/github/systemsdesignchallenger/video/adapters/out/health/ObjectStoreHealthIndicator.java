package io.github.systemsdesignchallenger.video.adapters.out.health;

import io.github.systemsdesignchallenger.video.application.ObjectStore;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.stereotype.Component;

@Component("objectStoreHealth")
public final class ObjectStoreHealthIndicator implements HealthIndicator {
  private final ObjectStore objects;

  public ObjectStoreHealthIndicator(ObjectStore objects) {
    this.objects = objects;
  }

  @Override
  public Health health() {
    return objects.ping() ? Health.up().build() : Health.down().build();
  }
}
