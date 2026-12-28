package io.github.systemsdesignchallenger.messaging.domain;

public record MessageText(String value) {
  public static final int MAX_LENGTH = 2000;

  public MessageText {
    if (value == null || value.isBlank() || value.length() > MAX_LENGTH) {
      throw new MessagingException(MessagingException.Kind.INVALID_REQUEST, "Message text is invalid");
    }
  }
}
