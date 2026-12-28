package io.github.systemsdesignchallenger.messaging.domain;

public record ClientMessageId(String value) {
  public ClientMessageId {
    if (value == null || !value.matches("^[A-Za-z0-9._-]{8,64}$")) {
      throw new MessagingException(MessagingException.Kind.INVALID_REQUEST, "Client message id is invalid");
    }
  }

  public static ClientMessageId parse(String raw) {
    return new ClientMessageId(raw);
  }
}
