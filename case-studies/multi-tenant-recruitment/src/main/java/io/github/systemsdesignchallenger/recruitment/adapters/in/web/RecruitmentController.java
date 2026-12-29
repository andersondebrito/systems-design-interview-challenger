package io.github.systemsdesignchallenger.recruitment.adapters.in.web;

import io.github.systemsdesignchallenger.recruitment.application.IdempotentResponse;
import io.github.systemsdesignchallenger.recruitment.application.RecruitmentService;
import io.github.systemsdesignchallenger.recruitment.application.RecruitmentView;
import io.github.systemsdesignchallenger.recruitment.domain.ActorId;
import io.github.systemsdesignchallenger.recruitment.domain.IdempotencyKey;
import io.github.systemsdesignchallenger.recruitment.domain.IfMatchVersion;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.security.Principal;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.ObjectMapper;

@RestController
@RequestMapping("/api/v1")
public class RecruitmentController {
  private final RecruitmentService recruitment;
  private final ObjectMapper mapper;

  public RecruitmentController(RecruitmentService recruitment, ObjectMapper mapper) {
    this.recruitment = recruitment;
    this.mapper = mapper;
  }

  @PostMapping("/jobs")
  ResponseEntity<RecruitmentView.JobView> createJob(
      Principal principal,
      @RequestHeader("Idempotency-Key") String idempotencyKey,
      @Valid @RequestBody CreateJobRequest request) {
    IdempotentResponse result = recruitment.createJob(
        ActorId.parse(principal.getName()), IdempotencyKey.parse(idempotencyKey), request.title());
    return ResponseEntity.status(result.status()).body(read(result.body(), RecruitmentView.JobView.class));
  }

  @PostMapping("/jobs/{id}/applications")
  ResponseEntity<RecruitmentView.ApplicationView> apply(
      Principal principal,
      @PathVariable UUID id,
      @RequestHeader("Idempotency-Key") String idempotencyKey,
      @Valid @RequestBody ApplyRequest request) {
    IdempotentResponse result = recruitment.apply(
        ActorId.parse(principal.getName()),
        IdempotencyKey.parse(idempotencyKey),
        id,
        request.candidateCode());
    return ResponseEntity.status(result.status()).body(read(result.body(), RecruitmentView.ApplicationView.class));
  }

  @GetMapping("/applications")
  RecruitmentView.ApplicationPage list(
      Principal principal,
      @RequestParam(required = false) String cursor,
      @RequestParam(required = false) String status,
      @RequestParam(required = false) Integer limit) {
    return recruitment.list(ActorId.parse(principal.getName()), cursor, status, limit);
  }

  @PatchMapping("/applications/{id}/status")
  RecruitmentView.ApplicationView changeStatus(
      Principal principal,
      @PathVariable UUID id,
      @RequestHeader("If-Match") String ifMatch,
      @Valid @RequestBody StatusRequest request) {
    return recruitment.changeStatus(
        ActorId.parse(principal.getName()), id, IfMatchVersion.parse(ifMatch), request.status());
  }

  @GetMapping("/applications/{id}/history")
  RecruitmentView.HistoryView history(Principal principal, @PathVariable UUID id) {
    return recruitment.history(ActorId.parse(principal.getName()), id);
  }

  @GetMapping("/ops/audit")
  RecruitmentView.AuditPage audit(Principal principal, @RequestParam(required = false) Integer limit) {
    return recruitment.audit(ActorId.parse(principal.getName()), limit);
  }

  @PostMapping("/ops/retention")
  RecruitmentView.RetentionResult retention(Principal principal) {
    return recruitment.retain(ActorId.parse(principal.getName()));
  }

  @GetMapping("/ops/diagnostics")
  RecruitmentView.Diagnostics diagnostics(Principal principal) {
    return recruitment.diagnostics(ActorId.parse(principal.getName()));
  }

  private <T> T read(String body, Class<T> type) {
    try {
      return mapper.readValue(body, type);
    } catch (Exception ex) {
      throw new IllegalStateException("JSON read failed", ex);
    }
  }

  public record CreateJobRequest(@NotBlank String title) {}

  public record ApplyRequest(@NotBlank String candidateCode) {}

  public record StatusRequest(@NotBlank String status) {}
}
