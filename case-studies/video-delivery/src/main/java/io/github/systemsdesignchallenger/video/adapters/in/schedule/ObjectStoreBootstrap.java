package io.github.systemsdesignchallenger.video.adapters.in.schedule;

import io.github.systemsdesignchallenger.video.application.ObjectStore;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class ObjectStoreBootstrap {
  private static final Logger log = LoggerFactory.getLogger(ObjectStoreBootstrap.class);

  private final ObjectStore objects;

  public ObjectStoreBootstrap(ObjectStore objects) {
    this.objects = objects;
  }

  @PostConstruct
  void ensureBucket() {
    try {
      objects.ensureBucket();
    } catch (RuntimeException ex) {
      log.warn("Object store bucket was not ready at startup");
    }
  }
}
