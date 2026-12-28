package io.github.systemsdesignchallenger.reservations.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DomainRulesTest {
  private static final Instant NOW = Instant.parse("2026-12-28T18:00:00Z");
  private static final OwnerId OWNER = OwnerId.parse("client-a");
  private static final UUID SLOT = UUID.fromString("11111111-1111-1111-1111-111111111111");

  @Test
  void holdConfirmCancelAndExpireFollowTheStateMachine() {
    Reservation held = Reservation.hold(UUID.randomUUID(), SLOT, OWNER, NOW, NOW.plusSeconds(120));
    assertEquals(ReservationStatus.HELD, held.status());

    Reservation confirmed = held.confirm(OWNER, NOW.plusSeconds(10));
    assertEquals(ReservationStatus.CONFIRMED, confirmed.status());
    assertEquals(1L, confirmed.version());

    Reservation cancelled = confirmed.cancel(OWNER, NOW.plusSeconds(20));
    assertEquals(ReservationStatus.CANCELLED, cancelled.status());

    Reservation expired = held.expire(NOW.plusSeconds(120));
    assertEquals(ReservationStatus.EXPIRED, expired.status());
  }

  @Test
  void illegalTransitionsAndForeignOwnersAreRejected() {
    Reservation held = Reservation.hold(UUID.randomUUID(), SLOT, OWNER, NOW, NOW.plusSeconds(120));
    Reservation confirmed = held.confirm(OWNER, NOW);
    assertThrows(ReservationException.class, () -> confirmed.expire(NOW.plusSeconds(200)));
    assertThrows(ReservationException.class, () -> held.confirm(OWNER, NOW.plusSeconds(120)));
    assertThrows(ReservationException.class, () -> held.confirm(OwnerId.parse("client-b"), NOW));
    assertThrows(ReservationException.class, () -> confirmed.cancel(OWNER, NOW).confirm(OWNER, NOW));
    assertThrows(ReservationException.class, () -> held.expire(NOW.plusSeconds(10)));
  }

  @Test
  void identifiersAndFingerprintsAreValidated() {
    assertThrows(ReservationException.class, () -> OwnerId.parse("Client A"));
    assertThrows(ReservationException.class, () -> IdempotencyKey.parse("short"));
    String first = RequestFingerprint.of("CREATE", SLOT);
    String second = RequestFingerprint.of("CREATE", SLOT);
    String other = RequestFingerprint.of("CONFIRM", SLOT);
    assertEquals(first, second);
    assertTrue(first.matches("^[0-9a-f]{64}$"));
    assertTrue(!first.equals(other));
    IdempotencyKey.parse("hold-key-1");
  }

  @Test
  void slotAndEventInvariantsHold() {
    Slot slot = new Slot(SLOT, "clinic-a", NOW, NOW.plusSeconds(1800));
    assertEquals("clinic-a", slot.resourceName());
    assertThrows(ReservationException.class, () -> new Slot(SLOT, "clinic-a", NOW, NOW));
    ReservationEvent event = new ReservationEvent(
        UUID.randomUUID(), ReservationEvent.HELD, ReservationEvent.VERSION, NOW, UUID.randomUUID(), SLOT, "HELD");
    assertEquals(ReservationEvent.HELD, event.eventType());
    assertThrows(ReservationException.class, () -> new ReservationEvent(
        null, ReservationEvent.HELD, 1, NOW, UUID.randomUUID(), SLOT, "HELD"));
    Reservation held = Reservation.hold(UUID.randomUUID(), SLOT, OWNER, NOW, NOW.plusSeconds(120));
    Reservation confirmed = held.confirm(OWNER, NOW);
    assertEquals(confirmed, confirmed.confirm(OWNER, NOW.plusSeconds(1)));
    assertEquals(ReservationStatus.CANCELLED, held.cancel(OWNER, NOW).cancel(OWNER, NOW).status());
    assertTrue(held.status().active());
    assertTrue(!ReservationStatus.EXPIRED.active());
    assertThrows(ReservationException.class, () -> Reservation.hold(UUID.randomUUID(), SLOT, OWNER, NOW, NOW));
    assertTrue(held.ownedBy(OWNER));
    assertEquals(ReservationException.Kind.CONFLICT, new ReservationException(
        ReservationException.Kind.CONFLICT, "taken").kind());
  }
}
