package io.github.systemsdesignchallenger.reservations.adapters.in.web;

import io.github.systemsdesignchallenger.reservations.application.CommandResult;
import io.github.systemsdesignchallenger.reservations.application.ReservationService;
import io.github.systemsdesignchallenger.reservations.application.ReservationView;
import io.github.systemsdesignchallenger.reservations.application.SlotView;
import io.github.systemsdesignchallenger.reservations.domain.OwnerId;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.security.Principal;
import java.util.List;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@RestController
@SecurityRequirement(name = "basic")
public class ReservationController {
  private final ReservationService reservations;

  public ReservationController(ReservationService reservations) {
    this.reservations = reservations;
  }

  @GetMapping("/api/v1/slots")
  @Operation(summary = "List the synthetic availability catalogue")
  List<SlotView> slots() {
    return reservations.listSlots();
  }

  @PostMapping("/api/v1/reservations")
  @Operation(summary = "Hold a slot")
  ResponseEntity<String> create(
      Principal principal,
      @RequestHeader("Idempotency-Key") String idempotencyKey,
      @Valid @RequestBody CreateReservationRequest request) {
    return respond(reservations.create(OwnerId.parse(principal.getName()), request.slotId(), idempotencyKey));
  }

  @GetMapping("/api/v1/reservations/{id}")
  @Operation(summary = "Read a reservation owned by the caller")
  ReservationView get(Principal principal, @PathVariable UUID id) {
    return reservations.get(OwnerId.parse(principal.getName()), id);
  }

  @PostMapping("/api/v1/reservations/{id}/confirm")
  @Operation(summary = "Confirm a held reservation")
  ResponseEntity<String> confirm(
      Principal principal,
      @PathVariable UUID id,
      @RequestHeader("Idempotency-Key") String idempotencyKey) {
    return respond(reservations.confirm(OwnerId.parse(principal.getName()), id, idempotencyKey));
  }

  @PostMapping("/api/v1/reservations/{id}/cancel")
  @Operation(summary = "Cancel a held or confirmed reservation")
  ResponseEntity<String> cancel(
      Principal principal,
      @PathVariable UUID id,
      @RequestHeader("Idempotency-Key") String idempotencyKey) {
    return respond(reservations.cancel(OwnerId.parse(principal.getName()), id, idempotencyKey));
  }

  private static ResponseEntity<String> respond(CommandResult result) {
    return ResponseEntity.status(result.status())
        .contentType(MediaType.APPLICATION_JSON)
        .header("Idempotent-Replay", Boolean.toString(result.replay()))
        .body(result.body());
  }

  public record CreateReservationRequest(@NotNull UUID slotId) {}
}
