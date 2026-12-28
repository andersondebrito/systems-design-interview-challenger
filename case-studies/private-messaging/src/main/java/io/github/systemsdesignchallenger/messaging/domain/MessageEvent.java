package io.github.systemsdesignchallenger.messaging.domain;

import java.time.Instant;
import java.util.UUID;

public record MessageEvent(
    UUID eventId,
    String eventType,
    int eventVersion,
    Instant occurredAt,
    String correlationId,
    UUID conversationId,
    UUID messageId,
    long sequence,
    String senderId) {

  public static final int VERSION = 1;
  public static final String PERSISTED = "message.persisted";
  public static final String READ = "conversation.read";

  public static MessageEvent persisted(
      Instant now, String correlationId, UUID conversationId, UUID messageId, long sequence, String senderId) {
    return new MessageEvent(
        UUID.randomUUID(), PERSISTED, VERSION, now, correlationId, conversationId, messageId, sequence, senderId);
  }
}
