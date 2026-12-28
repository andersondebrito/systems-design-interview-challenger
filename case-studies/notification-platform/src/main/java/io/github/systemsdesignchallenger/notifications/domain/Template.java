package io.github.systemsdesignchallenger.notifications.domain;

import java.util.Arrays;
import java.util.List;

public record Template(String id, int version, Channel channel, String body, List<String> requiredKeys) {
  public Template {
    if (id == null || !id.matches("^[a-z][a-z0-9-]{0,31}$") || version < 1 || channel == null
        || body == null || body.isBlank() || body.length() > 256 || requiredKeys == null) {
      throw new NotificationException(NotificationException.Kind.INVALID_REQUEST, "Template is invalid");
    }
    requiredKeys = List.copyOf(requiredKeys);
  }

  public static Template of(String id, int version, Channel channel, String body, String requiredKeys) {
    List<String> keys = requiredKeys == null || requiredKeys.isBlank()
        ? List.of()
        : Arrays.stream(requiredKeys.split(",")).map(String::trim).filter(key -> !key.isEmpty()).toList();
    return new Template(id, version, channel, body, keys);
  }

  public String render(Payload payload) {
    for (String key : requiredKeys) {
      if (!payload.values().containsKey(key) || payload.values().get(key).isBlank()) {
        throw new NotificationException(NotificationException.Kind.INVALID_REQUEST, "Payload is missing " + key);
      }
    }
    String rendered = body;
    for (var entry : payload.values().entrySet()) {
      rendered = rendered.replace("{{" + entry.getKey() + "}}", entry.getValue());
    }
    if (rendered.contains("{{")) {
      throw new NotificationException(NotificationException.Kind.INVALID_REQUEST, "Template could not be rendered");
    }
    return rendered;
  }
}
