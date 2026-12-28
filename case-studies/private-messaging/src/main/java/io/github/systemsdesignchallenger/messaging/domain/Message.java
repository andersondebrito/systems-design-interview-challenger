package io.github.systemsdesignchallenger.messaging.domain;

import java.time.Instant;
import java.util.UUID;

public record Message(
    UUID id,
    UUID conversationId,
    MemberId senderId,
    ClientMessageId clientMessageId,
    long sequence,
    MessageText text,
    Instant createdAt) {

  public Message {
    if (sequence < 1) {
      throw new MessagingException(MessagingException.Kind.INVALID_REQUEST, "Sequence is invalid");
    }
  }
}
