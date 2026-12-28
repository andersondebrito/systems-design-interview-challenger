package io.github.systemsdesignchallenger.reservations.application;

import io.github.systemsdesignchallenger.reservations.domain.OwnerId;
import io.github.systemsdesignchallenger.reservations.domain.Reservation;
import io.github.systemsdesignchallenger.reservations.domain.ReservationEvent;
import io.github.systemsdesignchallenger.reservations.domain.Slot;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ReservationStore {
  List<SlotView> listSlots();

  Optional<Slot> lockSlot(UUID slotId);

  Optional<Reservation> findReservation(UUID id);

  Optional<Reservation> lockReservation(UUID id);

  boolean insertHold(Reservation reservation);

  boolean updateIfVersion(Reservation reservation, long expectedVersion);

  List<Reservation> claimExpiredHolds(Instant now, int batchSize);

  Optional<StoredResponse> findIdempotency(OwnerId owner, String action, String key);

  void saveIdempotency(OwnerId owner, String action, String key, StoredResponse response, Instant now);

  void insertOutbox(ReservationEvent event, String payload);

  List<OutboxRecord> claimUnpublished(int batchSize);

  void markPublished(UUID eventId, Instant now);

  void markPublishFailed(UUID eventId, String error);

  boolean insertInbox(UUID eventId, Instant now);

  void upsertProjection(UUID slotId, UUID reservationId, String status, UUID eventId, Instant now);

  Optional<ProjectionView> findProjection(UUID slotId);

  record OutboxRecord(UUID eventId, String partitionKey, String payload) {}

  record ProjectionView(UUID slotId, UUID reservationId, String status, UUID lastEventId) {}
}
