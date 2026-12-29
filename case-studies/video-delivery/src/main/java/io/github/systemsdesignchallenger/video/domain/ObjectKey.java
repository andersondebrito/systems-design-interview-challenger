package io.github.systemsdesignchallenger.video.domain;

import java.util.UUID;

public record ObjectKey(String value) {
  public ObjectKey {
    if (value == null || !value.matches("^assets/[a-z0-9][a-z0-9-]{0,31}/[0-9a-f-]{36}/(source\\.mp4|manifest\\.json)$")) {
      throw new VideoException(VideoException.Kind.INVALID_REQUEST, "Object key is invalid");
    }
  }

  public static ObjectKey source(OwnerId owner, UUID assetId) {
    return new ObjectKey("assets/" + owner.value() + "/" + assetId + "/source.mp4");
  }

  public static ObjectKey manifest(OwnerId owner, UUID assetId) {
    return new ObjectKey("assets/" + owner.value() + "/" + assetId + "/manifest.json");
  }
}
