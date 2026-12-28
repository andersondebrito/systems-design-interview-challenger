package io.github.systemsdesignchallenger.messaging.application;

import java.util.UUID;

public record ReadReceiptView(UUID conversationId, String memberId, long readSequence) {}
