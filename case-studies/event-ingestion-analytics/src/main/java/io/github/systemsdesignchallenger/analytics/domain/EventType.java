package io.github.systemsdesignchallenger.analytics.domain;

public enum EventType {
  PAGE_VIEW,
  CLICK,
  PURCHASE;

  public static EventType parse(String value) {
    if (value == null || value.isBlank()) {
      throw new AnalyticsException(AnalyticsException.Kind.INVALID_REQUEST, "Event type is required");
    }
    try {
      return EventType.valueOf(value);
    } catch (IllegalArgumentException ex) {
      throw new AnalyticsException(AnalyticsException.Kind.INVALID_REQUEST, "Event type is not allowed");
    }
  }
}
