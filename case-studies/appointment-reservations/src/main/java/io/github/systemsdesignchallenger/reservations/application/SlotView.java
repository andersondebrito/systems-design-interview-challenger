package io.github.systemsdesignchallenger.reservations.application;

import java.time.Instant;
import java.util.UUID;

public record SlotView(
    UUID id, String resourceName, Instant startsAt, Instant endsAt, boolean available) {}
