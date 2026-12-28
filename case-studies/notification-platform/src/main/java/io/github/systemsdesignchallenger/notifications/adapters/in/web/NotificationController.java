package io.github.systemsdesignchallenger.notifications.adapters.in.web;

import io.github.systemsdesignchallenger.notifications.application.BacklogView;
import io.github.systemsdesignchallenger.notifications.application.CommandResult;
import io.github.systemsdesignchallenger.notifications.application.NotificationService;
import io.github.systemsdesignchallenger.notifications.application.NotificationStore;
import io.github.systemsdesignchallenger.notifications.application.NotificationView;
import io.github.systemsdesignchallenger.notifications.domain.OwnerId;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.security.Principal;
import java.util.List;
import java.util.Map;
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
public class NotificationController {
  private final NotificationService notifications;

  public NotificationController(NotificationService notifications) {
    this.notifications = notifications;
  }

  @PostMapping("/api/v1/notifications")
  @Operation(summary = "Accept a notification command")
  ResponseEntity<String> create(
      Principal principal,
      @RequestHeader("Idempotency-Key") String idempotencyKey,
      @Valid @RequestBody CreateNotificationRequest request) {
    return respond(notifications.create(
        OwnerId.parse(principal.getName()),
        request.templateId(),
        request.channel(),
        request.recipient(),
        request.payload(),
        idempotencyKey));
  }

  @GetMapping("/api/v1/notifications/{id}")
  @Operation(summary = "Read a notification owned by the caller")
  NotificationView get(Principal principal, @PathVariable UUID id) {
    return notifications.get(OwnerId.parse(principal.getName()), id);
  }

  @PostMapping("/api/v1/notifications/{id}/retry")
  @Operation(summary = "Retry a terminal failure")
  ResponseEntity<String> retry(
      Principal principal,
      @PathVariable UUID id,
      @RequestHeader("Idempotency-Key") String idempotencyKey) {
    return respond(notifications.retry(OwnerId.parse(principal.getName()), id, idempotencyKey));
  }

  @GetMapping("/api/v1/ops/backlog")
  @Operation(summary = "Show backlog counts by status")
  BacklogView backlog() {
    return notifications.backlog();
  }

  @GetMapping("/api/v1/ops/dead-letters")
  @Operation(summary = "Inspect recorded dead letters")
  List<NotificationStore.DeadLetter> deadLetters() {
    return notifications.deadLetters();
  }

  @PostMapping("/api/v1/ops/dead-letters/{eventId}/replay")
  @Operation(summary = "Replay one recorded dead letter")
  ResponseEntity<String> replay(
      Principal principal,
      @PathVariable UUID eventId,
      @RequestHeader("Idempotency-Key") String idempotencyKey) {
    return respond(notifications.replayDeadLetter(OwnerId.parse(principal.getName()), eventId, idempotencyKey));
  }

  private static ResponseEntity<String> respond(CommandResult result) {
    return ResponseEntity.status(result.status())
        .contentType(MediaType.APPLICATION_JSON)
        .header("Idempotent-Replay", Boolean.toString(result.replay()))
        .body(result.body());
  }

  public record CreateNotificationRequest(
      @NotBlank String templateId,
      @NotBlank String channel,
      @NotBlank String recipient,
      @NotNull Map<String, String> payload) {}
}
