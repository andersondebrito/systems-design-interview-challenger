package io.github.systemsdesignchallenger.messaging.application;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ConversationView(UUID id, List<String> members, Instant createdAt) {}
