package io.github.systemsdesignchallenger.messaging.domain;

public record ReadWatermark(long sequence) {
  public ReadWatermark {
    if (sequence < 0) {
      throw new MessagingException(MessagingException.Kind.INVALID_REQUEST, "Read sequence is invalid");
    }
  }

  public ReadWatermark advance(long requested, long conversationHigh) {
    if (requested < 1 || requested > conversationHigh) {
      throw new MessagingException(MessagingException.Kind.INVALID_REQUEST, "Read sequence is outside the conversation");
    }
    return requested > sequence ? new ReadWatermark(requested) : this;
  }
}
