package io.github.systemsdesignchallenger.reservations.application;

import io.github.systemsdesignchallenger.reservations.domain.IdempotencyKey;
import io.github.systemsdesignchallenger.reservations.domain.OwnerId;
import io.github.systemsdesignchallenger.reservations.domain.RequestFingerprint;
import io.github.systemsdesignchallenger.reservations.domain.Reservation;
import io.github.systemsdesignchallenger.reservations.domain.ReservationEvent;
import io.github.systemsdesignchallenger.reservations.domain.ReservationException;
import io.github.systemsdesignchallenger.reservations.domain.ReservationStatus;
import io.github.systemsdesignchallenger.reservations.domain.Slot;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.ObjectMapper;

public final class ReservationService {
  private static final Logger log = LoggerFactory.getLogger(ReservationService.class);

  private final ReservationStore store;
  private final UnitOfWork unitOfWork;
  private final Clock clock;
  private final Duration holdTtl;
  private final ObjectMapper mapper;
  private final ReservationMetrics metrics;

  public ReservationService(
      ReservationStore store,
      UnitOfWork unitOfWork,
      Clock clock,
      Duration holdTtl,
      ObjectMapper mapper,
      ReservationMetrics metrics) {
    this.store = store;
    this.unitOfWork = unitOfWork;
    this.clock = clock;
    this.holdTtl = holdTtl;
    this.mapper = mapper;
    this.metrics = metrics;
  }

  public List<SlotView> listSlots() {
    return store.listSlots();
  }

  public ReservationView get(OwnerId owner, UUID reservationId) {
    Reservation reservation = store.findReservation(reservationId)
        .orElseThrow(() -> new ReservationException(ReservationException.Kind.NOT_FOUND, "Reservation not found"));
    if (!reservation.ownedBy(owner)) {
      throw new ReservationException(ReservationException.Kind.FORBIDDEN, "Reservation belongs to another owner");
    }
    return ReservationView.from(reservation);
  }

  public CommandResult create(OwnerId owner, UUID slotId, String idempotencyKey) {
    return create(owner, slotId, idempotencyKey, false);
  }

  public CommandResult create(OwnerId owner, UUID slotId, String idempotencyKey, boolean failBeforeCommit) {
    IdempotencyKey key = IdempotencyKey.parse(idempotencyKey);
    String hash = RequestFingerprint.of("CREATE", slotId);
    return unitOfWork.call(() -> replayOrRun(owner, "CREATE", key, hash, () -> {
      Instant now = clock.instant();
      Slot slot = store.lockSlot(slotId)
          .orElseThrow(() -> new ReservationException(ReservationException.Kind.NOT_FOUND, "Slot not found"));
      Reservation hold = Reservation.hold(UUID.randomUUID(), slot.id(), owner, now, now.plus(holdTtl));
      if (!store.insertHold(hold)) {
        metrics.record("create", "conflict");
        throw new ReservationException(ReservationException.Kind.CONFLICT, "Slot already has an active reservation");
      }
      writeEvent(hold, ReservationEvent.HELD, now);
      if (failBeforeCommit) {
        throw new IllegalStateException("Injected failure before commit");
      }
      metrics.record("create", "held");
      log.info("Held reservation id={} slot={}", hold.id(), hold.slotId());
      return new CommandResult(201, write(ReservationView.from(hold)), false);
    }));
  }

  public CommandResult confirm(OwnerId owner, UUID reservationId, String idempotencyKey) {
    IdempotencyKey key = IdempotencyKey.parse(idempotencyKey);
    String hash = RequestFingerprint.of("CONFIRM", reservationId);
    return unitOfWork.call(() -> replayOrRun(owner, "CONFIRM", key, hash, () -> {
      Instant now = clock.instant();
      Reservation current = requireOwned(owner, reservationId);
      if (current.status() == ReservationStatus.HELD && !current.expiresAt().isAfter(now)) {
        expireLocked(current, now);
        metrics.record("confirm", "expired");
        throw new ReservationException(ReservationException.Kind.ILLEGAL_TRANSITION, "Hold has expired");
      }
      Reservation confirmed = current.confirm(owner, now);
      if (persistTransition(current, confirmed)) {
        writeEvent(confirmed, ReservationEvent.CONFIRMED, now);
      }
      metrics.record("confirm", "confirmed");
      log.info("Confirmed reservation id={} slot={}", confirmed.id(), confirmed.slotId());
      return new CommandResult(200, write(ReservationView.from(confirmed)), false);
    }));
  }

  public CommandResult cancel(OwnerId owner, UUID reservationId, String idempotencyKey) {
    IdempotencyKey key = IdempotencyKey.parse(idempotencyKey);
    String hash = RequestFingerprint.of("CANCEL", reservationId);
    return unitOfWork.call(() -> replayOrRun(owner, "CANCEL", key, hash, () -> {
      Instant now = clock.instant();
      Reservation current = requireOwned(owner, reservationId);
      Reservation cancelled = current.cancel(owner, now);
      if (persistTransition(current, cancelled)) {
        writeEvent(cancelled, ReservationEvent.CANCELLED, now);
      }
      metrics.record("cancel", "cancelled");
      log.info("Cancelled reservation id={} slot={}", cancelled.id(), cancelled.slotId());
      return new CommandResult(200, write(ReservationView.from(cancelled)), false);
    }));
  }

  public int expireDue(int batchSize) {
    Instant now = clock.instant();
    return unitOfWork.call(() -> {
      int expired = 0;
      for (Reservation hold : store.claimExpiredHolds(now, batchSize)) {
        if (expireLocked(hold, now)) {
          expired++;
        }
      }
      return expired;
    });
  }

  private boolean expireLocked(Reservation hold, Instant now) {
    Reservation expired = hold.expire(now);
    if (!store.updateIfVersion(expired, hold.version())) {
      return false;
    }
    writeEvent(expired, ReservationEvent.EXPIRED, now);
    metrics.record("expire", "expired");
    log.info("Expired reservation id={} slot={}", expired.id(), expired.slotId());
    return true;
  }

  private Reservation requireOwned(OwnerId owner, UUID reservationId) {
    Reservation current = store.lockReservation(reservationId)
        .orElseThrow(() -> new ReservationException(ReservationException.Kind.NOT_FOUND, "Reservation not found"));
    if (!current.ownedBy(owner)) {
      throw new ReservationException(ReservationException.Kind.FORBIDDEN, "Reservation belongs to another owner");
    }
    return current;
  }

  private boolean persistTransition(Reservation current, Reservation next) {
    if (current.status() == next.status() && current.version() == next.version()) {
      return false;
    }
    if (!store.updateIfVersion(next, current.version())) {
      throw new ReservationException(ReservationException.Kind.CONFLICT, "Reservation changed concurrently");
    }
    return true;
  }

  private CommandResult replayOrRun(
      OwnerId owner, String action, IdempotencyKey key, String hash, java.util.function.Supplier<CommandResult> work) {
    var existing = store.findIdempotency(owner, action, key.value());
    if (existing.isPresent()) {
      StoredResponse stored = existing.get();
      if (!stored.requestHash().equals(hash)) {
        metrics.record(action.toLowerCase(), "idempotency_conflict");
        throw new ReservationException(
            ReservationException.Kind.IDEMPOTENCY_CONFLICT, "Idempotency-Key was reused with a different payload");
      }
      metrics.record(action.toLowerCase(), "replay");
      return new CommandResult(stored.status(), stored.body(), true);
    }
    try {
      CommandResult result = work.get();
      store.saveIdempotency(owner, action, key.value(), new StoredResponse(hash, result.status(), result.body()), clock.instant());
      return result;
    } catch (ReservationException ex) {
      if (ex.kind() == ReservationException.Kind.CONFLICT
          || ex.kind() == ReservationException.Kind.ILLEGAL_TRANSITION
          || ex.kind() == ReservationException.Kind.NOT_FOUND
          || ex.kind() == ReservationException.Kind.FORBIDDEN) {
        String body = problemBody(ex);
        int status = statusOf(ex);
        store.saveIdempotency(owner, action, key.value(), new StoredResponse(hash, status, body), clock.instant());
        return new CommandResult(status, body, false);
      }
      throw ex;
    }
  }

  private void writeEvent(Reservation reservation, String type, Instant now) {
    ReservationEvent event = new ReservationEvent(
        UUID.randomUUID(),
        type,
        ReservationEvent.VERSION,
        now,
        reservation.id(),
        reservation.slotId(),
        reservation.status().name());
    store.insertOutbox(event, write(event));
  }

  private String write(Object value) {
    try {
      return mapper.writeValueAsString(value);
    } catch (Exception ex) {
      throw new IllegalStateException("JSON serialization failed", ex);
    }
  }

  private String problemBody(ReservationException ex) {
    return "{\"detail\":\"" + ex.getMessage() + "\",\"status\":" + statusOf(ex) + "}";
  }

  static int statusOf(ReservationException ex) {
    return switch (ex.kind()) {
      case INVALID_REQUEST -> 400;
      case NOT_FOUND -> 404;
      case FORBIDDEN -> 403;
      case CONFLICT, ILLEGAL_TRANSITION, IDEMPOTENCY_CONFLICT -> 409;
    };
  }
}
