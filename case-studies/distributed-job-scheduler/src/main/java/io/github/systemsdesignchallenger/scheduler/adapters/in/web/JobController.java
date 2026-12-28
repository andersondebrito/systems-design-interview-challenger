package io.github.systemsdesignchallenger.scheduler.adapters.in.web;

import io.github.systemsdesignchallenger.scheduler.application.BacklogView;
import io.github.systemsdesignchallenger.scheduler.application.CommandResult;
import io.github.systemsdesignchallenger.scheduler.application.JobService;
import io.github.systemsdesignchallenger.scheduler.application.JobView;
import io.github.systemsdesignchallenger.scheduler.application.RunView;
import io.github.systemsdesignchallenger.scheduler.domain.OwnerId;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.security.Principal;
import java.time.Instant;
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
public class JobController {
  private final JobService jobs;

  public JobController(JobService jobs) {
    this.jobs = jobs;
  }

  @PostMapping("/api/v1/jobs")
  @Operation(summary = "Create a one-time or bounded fixed-interval job")
  ResponseEntity<String> create(
      Principal principal,
      @RequestHeader("Idempotency-Key") String idempotencyKey,
      @Valid @RequestBody CreateJobRequest request) {
    return respond(jobs.create(
        OwnerId.parse(principal.getName()),
        request.jobType(),
        request.scheduleKind(),
        request.runAt(),
        request.intervalSeconds(),
        request.maxOccurrences(),
        request.misfirePolicy(),
        request.catchUpLimit(),
        request.payload(),
        idempotencyKey));
  }

  @GetMapping("/api/v1/jobs/{id}")
  @Operation(summary = "Read a job owned by the caller")
  JobView get(Principal principal, @PathVariable UUID id) {
    return jobs.get(OwnerId.parse(principal.getName()), id);
  }

  @PostMapping("/api/v1/jobs/{id}/pause")
  @Operation(summary = "Pause an active job")
  ResponseEntity<String> pause(
      Principal principal, @PathVariable UUID id, @RequestHeader("Idempotency-Key") String idempotencyKey) {
    return respond(jobs.pause(OwnerId.parse(principal.getName()), id, idempotencyKey));
  }

  @PostMapping("/api/v1/jobs/{id}/resume")
  @Operation(summary = "Resume a paused job")
  ResponseEntity<String> resume(
      Principal principal, @PathVariable UUID id, @RequestHeader("Idempotency-Key") String idempotencyKey) {
    return respond(jobs.resume(OwnerId.parse(principal.getName()), id, idempotencyKey));
  }

  @GetMapping("/api/v1/jobs/{id}/runs")
  @Operation(summary = "List runs for a job owned by the caller")
  List<RunView> runs(Principal principal, @PathVariable UUID id) {
    return jobs.runs(OwnerId.parse(principal.getName()), id);
  }

  @GetMapping("/api/v1/ops/backlog")
  @Operation(summary = "Show job and run backlog counts")
  BacklogView backlog() {
    return jobs.backlog();
  }

  private static ResponseEntity<String> respond(CommandResult result) {
    return ResponseEntity.status(result.status())
        .contentType(MediaType.APPLICATION_JSON)
        .header("Idempotent-Replay", Boolean.toString(result.replay()))
        .body(result.body());
  }

  public record CreateJobRequest(
      @NotBlank String jobType,
      @NotBlank String scheduleKind,
      @NotNull Instant runAt,
      Integer intervalSeconds,
      Integer maxOccurrences,
      String misfirePolicy,
      Integer catchUpLimit,
      @NotNull Map<String, String> payload) {}
}
