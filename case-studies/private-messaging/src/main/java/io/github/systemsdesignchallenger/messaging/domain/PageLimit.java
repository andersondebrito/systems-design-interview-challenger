package io.github.systemsdesignchallenger.messaging.domain;

public record PageLimit(int value) {
  public PageLimit {
    if (value < 1 || value > 50) {
      throw new MessagingException(MessagingException.Kind.INVALID_REQUEST, "Limit must be between 1 and 50");
    }
  }

  public static PageLimit parse(Integer raw) {
    return new PageLimit(raw == null ? 20 : raw);
  }
}
