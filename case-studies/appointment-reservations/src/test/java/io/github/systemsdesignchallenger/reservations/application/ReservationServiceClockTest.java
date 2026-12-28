package io.github.systemsdesignchallenger.reservations.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.github.systemsdesignchallenger.reservations.domain.OwnerId;
import io.github.systemsdesignchallenger.reservations.domain.Reservation;
import io.github.systemsdesignchallenger.reservations.domain.ReservationStatus;
import io.github.systemsdesignchallenger.reservations.domain.Slot;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class ReservationServiceClockTest {
  private static final UUID SLOT = UUID.fromString("11111111-1111-1111-1111-111111111111");
  private static final OwnerId OWNER = OwnerId.parse("client-a");
  private static final Instant START = Instant.parse("2026-12-28T18:00:00Z");

  @Test
  void holdExpiryIsComputedFromTheInjectedClock() {
    MutableClock clock = new MutableClock(START);
    AtomicReference<Reservation> stored = new AtomicReference<>();
    ReservationService service = service(clock, stored);

    CommandResult created = service.create(OWNER, SLOT, "clock-hold-1");

    assertEquals(201, created.status());
    assertEquals(START.plusSeconds(120), stored.get().expiresAt());
    assertTrue(created.body().contains("\"expiresAt\":\"2026-12-28T18:02:00Z\""));
  }

  @Test
  void confirmAfterHoldTtlUsesTheInjectedClock() {
    MutableClock clock = new MutableClock(START);
    AtomicReference<Reservation> stored = new AtomicReference<>();
    ReservationService service = service(clock, stored);

    CommandResult created = service.create(OWNER, SLOT, "clock-hold-2");
    UUID reservationId = stored.get().id();
    clock.set(START.plusSeconds(120));

    CommandResult confirmed = service.confirm(OWNER, reservationId, "clock-confirm-2");

    assertEquals(201, created.status());
    assertEquals(409, confirmed.status());
    assertEquals(ReservationStatus.EXPIRED, stored.get().status());
  }

  private static ReservationService service(Clock clock, AtomicReference<Reservation> stored) {
    ReservationStore store = mock(ReservationStore.class);
    when(store.findIdempotency(any(), any(), any())).thenReturn(Optional.empty());
    when(store.lockSlot(SLOT)).thenReturn(Optional.of(
        new Slot(SLOT, "clinic-a", START, START.plusSeconds(1800))));
    when(store.insertHold(any())).thenAnswer(invocation -> {
      stored.set(invocation.getArgument(0));
      return true;
    });
    when(store.lockReservation(any())).thenAnswer(invocation -> Optional.ofNullable(stored.get()));
    when(store.updateIfVersion(any(), any(Long.class))).thenAnswer(invocation -> {
      stored.set(invocation.getArgument(0));
      return true;
    });
    return new ReservationService(
        store,
        new UnitOfWork() {
          @Override
          public <T> T call(java.util.function.Supplier<T> work) {
            return work.get();
          }
        },
        clock,
        Duration.ofSeconds(120),
        new ObjectMapper(),
        (action, outcome) -> {});
  }

  private static final class MutableClock extends Clock {
    private Instant instant;

    private MutableClock(Instant instant) {
      this.instant = instant;
    }

    private void set(Instant instant) {
      this.instant = instant;
    }

    @Override
    public ZoneOffset getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(java.time.ZoneId zone) {
      return Clock.fixed(instant, zone);
    }

    @Override
    public Instant instant() {
      return instant;
    }
  }
}
