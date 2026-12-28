package io.github.systemsdesignchallenger.messaging.domain;

public record HistoryCursor(long beforeSequence) {
  public HistoryCursor {
    if (beforeSequence < 1) {
      throw new MessagingException(MessagingException.Kind.INVALID_REQUEST, "Cursor is invalid");
    }
  }

  public static HistoryCursor parse(String raw) {
    if (raw == null || raw.isBlank()) {
      return null;
    }
    try {
      return new HistoryCursor(Long.parseLong(raw));
    } catch (NumberFormatException ex) {
      throw new MessagingException(MessagingException.Kind.INVALID_REQUEST, "Cursor is invalid");
    }
  }
}
