package io.github.systemsdesignchallenger.video.application;

import io.github.systemsdesignchallenger.video.domain.ObjectKey;
import java.time.Duration;

public interface ObjectStore {
  void ensureBucket();

  boolean ping();

  SignedUrl presignPut(ObjectKey key, String contentType, Duration ttl);

  SignedUrl presignGet(ObjectKey key, Duration ttl);

  ObjectHead head(ObjectKey key);

  void put(ObjectKey key, byte[] body, String contentType);

  void delete(ObjectKey key);
}
