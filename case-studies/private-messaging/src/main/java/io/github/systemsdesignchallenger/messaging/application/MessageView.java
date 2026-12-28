package io.github.systemsdesignchallenger.messaging.application;

import java.time.Instant;
import java.util.UUID;

public record MessageView(
    UUID id,
    UUID conversationId,
    String senderId,
    String clientMessageId,
    long sequence,
    String text,
    String deliveryState,
    Instant createdAt) {}
