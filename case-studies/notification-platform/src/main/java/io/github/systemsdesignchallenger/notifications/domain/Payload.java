package io.github.systemsdesignchallenger.notifications.domain;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

public record Payload(Map<String, String> values) {
  public Payload {
    if (values == null || values.size() > 8) {
      throw new NotificationException(NotificationException.Kind.INVALID_REQUEST, "Payload is invalid");
    }
    Map<String, String> copy = new TreeMap<>();
    int total = 0;
    for (Map.Entry<String, String> entry : values.entrySet()) {
      String key = entry.getKey();
      String value = entry.getValue();
      if (key == null || !key.matches("^[a-z][a-z0-9_]{0,31}$") || value == null || value.length() > 128) {
        throw new NotificationException(NotificationException.Kind.INVALID_REQUEST, "Payload is invalid");
      }
      total += key.length() + value.length();
      copy.put(key, value);
    }
    if (total > 512) {
      throw new NotificationException(NotificationException.Kind.INVALID_REQUEST, "Payload is invalid");
    }
    values = Map.copyOf(copy);
  }

  public String canonical() {
    StringBuilder builder = new StringBuilder();
    new TreeMap<>(values).forEach((key, value) -> builder.append(key).append('=').append(value).append(';'));
    return builder.toString();
  }

  public Map<String, String> asMap() {
    return new LinkedHashMap<>(values);
  }
}
