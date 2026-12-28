package io.github.systemsdesignchallenger.ratelimiter.adapters.in.web;

import io.github.systemsdesignchallenger.ratelimiter.application.AdmissionService;
import io.github.systemsdesignchallenger.ratelimiter.domain.AdmissionDecision;
import io.github.systemsdesignchallenger.ratelimiter.domain.PrincipalId;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import java.security.Principal;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@SecurityRequirement(name = "basic")
public class AdmissionController {
  private final AdmissionService admissions;

  public AdmissionController(AdmissionService admissions) {
    this.admissions = admissions;
  }

  @PostMapping("/api/v1/admissions")
  @Operation(summary = "Ask the demo policy for an admission decision")
  AdmissionDecision admit(
      Principal principal, @Valid @RequestBody AdmissionRequest request, HttpServletResponse response) {
    AdmissionDecision decision = admissions.admit(
        PrincipalId.parse(principal.getName()), request.policy(), request.cost());
    RateLimitHeaders.write(response, decision);
    return decision;
  }

  @GetMapping("/api/v1/sample")
  @Operation(summary = "Protected sample endpoint enforced by the rate-limit filter")
  Map<String, Object> sample() {
    return Map.of("ok", true, "endpoint", "sample");
  }

  @GetMapping("/api/v1/low-risk")
  @Operation(summary = "Low-risk endpoint whose policy fails open")
  Map<String, Object> lowRisk() {
    return Map.of("ok", true, "endpoint", "low-risk");
  }

  public record AdmissionRequest(
      @NotBlank String policy, @Min(1) @Max(10_000) int cost) {}
}
