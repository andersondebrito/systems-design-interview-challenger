package io.github.systemsdesignchallenger.reservations.adapters.out.postgres;

import io.github.systemsdesignchallenger.reservations.application.ReservationStore;
import io.github.systemsdesignchallenger.reservations.application.SlotView;
import io.github.systemsdesignchallenger.reservations.application.StoredResponse;
import io.github.systemsdesignchallenger.reservations.domain.OwnerId;
import io.github.systemsdesignchallenger.reservations.domain.Reservation;
import io.github.systemsdesignchallenger.reservations.domain.ReservationEvent;
import io.github.systemsdesignchallenger.reservations.domain.ReservationStatus;
import io.github.systemsdesignchallenger.reservations.domain.Slot;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

public final class JdbcReservationStore implements ReservationStore {
  private final JdbcClient jdbc;

  public JdbcReservationStore(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public List<SlotView> listSlots() {
    return jdbc.sql("""
            SELECT s.id, s.resource_name, s.starts_at, s.ends_at,
                   NOT EXISTS (
                     SELECT 1 FROM reservations r
                     WHERE r.slot_id = s.id AND r.status IN ('HELD', 'CONFIRMED')
                   ) AS available
            FROM slots s
            ORDER BY s.starts_at, s.id
            """)
        .query((rs, row) -> new SlotView(
            rs.getObject("id", UUID.class),
            rs.getString("resource_name"),
            instant(rs, "starts_at"),
            instant(rs, "ends_at"),
            rs.getBoolean("available")))
        .list();
  }

  @Override
  public Optional<Slot> lockSlot(UUID slotId) {
    return jdbc.sql("""
            SELECT id, resource_name, starts_at, ends_at
            FROM slots WHERE id = :id FOR UPDATE
            """)
        .param("id", slotId)
        .query((rs, row) -> new Slot(
            rs.getObject("id", UUID.class),
            rs.getString("resource_name"),
            instant(rs, "starts_at"),
            instant(rs, "ends_at")))
        .optional();
  }

  @Override
  public Optional<Reservation> findReservation(UUID id) {
    return jdbc.sql(reservationSelect() + " WHERE id = :id")
        .param("id", id)
        .query(this::mapReservation)
        .optional();
  }

  @Override
  public Optional<Reservation> lockReservation(UUID id) {
    return jdbc.sql(reservationSelect() + " WHERE id = :id FOR UPDATE")
        .param("id", id)
        .query(this::mapReservation)
        .optional();
  }

  @Override
  public boolean insertHold(Reservation reservation) {
    int inserted = jdbc.sql("""
            INSERT INTO reservations
              (id, slot_id, owner_id, status, version, created_at, updated_at, expires_at)
            VALUES
              (:id, :slotId, :owner, :status, :version, :createdAt, :updatedAt, :expiresAt)
            ON CONFLICT (slot_id) WHERE status IN ('HELD', 'CONFIRMED') DO NOTHING
            """)
        .param("id", reservation.id())
        .param("slotId", reservation.slotId())
        .param("owner", reservation.owner().value())
        .param("status", reservation.status().name())
        .param("version", reservation.version())
        .param("createdAt", Timestamp.from(reservation.createdAt()))
        .param("updatedAt", Timestamp.from(reservation.updatedAt()))
        .param("expiresAt", Timestamp.from(reservation.expiresAt()))
        .update();
    return inserted == 1;
  }

  @Override
  public boolean updateIfVersion(Reservation reservation, long expectedVersion) {
    int updated = jdbc.sql("""
            UPDATE reservations
            SET status = :status, version = :version, updated_at = :updatedAt
            WHERE id = :id AND version = :expected
            """)
        .param("status", reservation.status().name())
        .param("version", reservation.version())
        .param("updatedAt", Timestamp.from(reservation.updatedAt()))
        .param("id", reservation.id())
        .param("expected", expectedVersion)
        .update();
    return updated == 1;
  }

  @Override
  public List<Reservation> claimExpiredHolds(Instant now, int batchSize) {
    return jdbc.sql(reservationSelect() + """
             WHERE status = 'HELD' AND expires_at <= :now
             ORDER BY expires_at, id
             LIMIT :batch
             FOR UPDATE SKIP LOCKED
            """)
        .param("now", Timestamp.from(now))
        .param("batch", batchSize)
        .query(this::mapReservation)
        .list();
  }

  @Override
  public Optional<StoredResponse> findIdempotency(OwnerId owner, String action, String key) {
    return jdbc.sql("""
            SELECT request_hash, response_status, response_body
            FROM idempotency_records
            WHERE owner_id = :owner AND action = :action AND idempotency_key = :key
            """)
        .param("owner", owner.value())
        .param("action", action)
        .param("key", key)
        .query((rs, row) -> new StoredResponse(
            rs.getString("request_hash"),
            rs.getInt("response_status"),
            rs.getString("response_body")))
        .optional();
  }

  @Override
  public void saveIdempotency(OwnerId owner, String action, String key, StoredResponse response, Instant now) {
    jdbc.sql("""
            INSERT INTO idempotency_records
              (owner_id, action, idempotency_key, request_hash, response_status, response_body, created_at)
            VALUES
              (:owner, :action, :key, :hash, :status, :body, :createdAt)
            ON CONFLICT (owner_id, action, idempotency_key) DO NOTHING
            """)
        .param("owner", owner.value())
        .param("action", action)
        .param("key", key)
        .param("hash", response.requestHash())
        .param("status", response.status())
        .param("body", response.body())
        .param("createdAt", Timestamp.from(now))
        .update();
  }

  @Override
  public void insertOutbox(ReservationEvent event, String payload) {
    jdbc.sql("""
            INSERT INTO outbox
              (event_id, event_type, event_version, aggregate_id, partition_key, payload, created_at)
            VALUES
              (:eventId, :eventType, :eventVersion, :aggregateId, :partitionKey, :payload, :createdAt)
            """)
        .param("eventId", event.eventId())
        .param("eventType", event.eventType())
        .param("eventVersion", event.eventVersion())
        .param("aggregateId", event.reservationId())
        .param("partitionKey", event.slotId().toString())
        .param("payload", payload)
        .param("createdAt", Timestamp.from(event.occurredAt()))
        .update();
  }

  @Override
  public List<OutboxRecord> claimUnpublished(int batchSize) {
    return jdbc.sql("""
            SELECT event_id, partition_key, payload
            FROM outbox
            WHERE published_at IS NULL
            ORDER BY created_at, event_id
            LIMIT :batch
            FOR UPDATE SKIP LOCKED
            """)
        .param("batch", batchSize)
        .query((rs, row) -> new OutboxRecord(
            rs.getObject("event_id", UUID.class),
            rs.getString("partition_key"),
            rs.getString("payload")))
        .list();
  }

  @Override
  public void markPublished(UUID eventId, Instant now) {
    jdbc.sql("UPDATE outbox SET published_at = :now, last_error = NULL WHERE event_id = :id AND published_at IS NULL")
        .param("now", Timestamp.from(now))
        .param("id", eventId)
        .update();
  }

  @Override
  public void markPublishFailed(UUID eventId, String error) {
    jdbc.sql("""
            UPDATE outbox
            SET attempts = attempts + 1, last_error = :error
            WHERE event_id = :id AND published_at IS NULL
            """)
        .param("error", error)
        .param("id", eventId)
        .update();
  }

  @Override
  public boolean insertInbox(UUID eventId, Instant now) {
    int inserted = jdbc.sql("""
            INSERT INTO consumer_inbox (event_id, processed_at)
            VALUES (:id, :now)
            ON CONFLICT (event_id) DO NOTHING
            """)
        .param("id", eventId)
        .param("now", Timestamp.from(now))
        .update();
    return inserted == 1;
  }

  @Override
  public void upsertProjection(UUID slotId, UUID reservationId, String status, UUID eventId, Instant now) {
    jdbc.sql("""
            INSERT INTO slot_projections (slot_id, reservation_id, status, last_event_id, updated_at)
            VALUES (:slotId, :reservationId, :status, :eventId, :now)
            ON CONFLICT (slot_id) DO UPDATE
            SET reservation_id = EXCLUDED.reservation_id,
                status = EXCLUDED.status,
                last_event_id = EXCLUDED.last_event_id,
                updated_at = EXCLUDED.updated_at
            """)
        .param("slotId", slotId)
        .param("reservationId", reservationId)
        .param("status", status)
        .param("eventId", eventId)
        .param("now", Timestamp.from(now))
        .update();
  }

  @Override
  public Optional<ProjectionView> findProjection(UUID slotId) {
    return jdbc.sql("""
            SELECT slot_id, reservation_id, status, last_event_id
            FROM slot_projections WHERE slot_id = :id
            """)
        .param("id", slotId)
        .query((rs, row) -> new ProjectionView(
            rs.getObject("slot_id", UUID.class),
            rs.getObject("reservation_id", UUID.class),
            rs.getString("status"),
            rs.getObject("last_event_id", UUID.class)))
        .optional();
  }

  private String reservationSelect() {
    return """
        SELECT id, slot_id, owner_id, status, version, created_at, updated_at, expires_at
        FROM reservations
        """;
  }

  private Reservation mapReservation(ResultSet rs, int row) throws SQLException {
    return new Reservation(
        rs.getObject("id", UUID.class),
        rs.getObject("slot_id", UUID.class),
        OwnerId.parse(rs.getString("owner_id")),
        ReservationStatus.valueOf(rs.getString("status")),
        rs.getLong("version"),
        instant(rs, "created_at"),
        instant(rs, "updated_at"),
        instant(rs, "expires_at"));
  }

  private static Instant instant(ResultSet rs, String column) throws SQLException {
    return rs.getTimestamp(column).toInstant();
  }
}
