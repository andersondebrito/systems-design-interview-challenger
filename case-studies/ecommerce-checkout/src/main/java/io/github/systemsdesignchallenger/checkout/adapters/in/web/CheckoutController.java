package io.github.systemsdesignchallenger.checkout.adapters.in.web;

import io.github.systemsdesignchallenger.checkout.application.CheckoutService;
import io.github.systemsdesignchallenger.checkout.application.CheckoutView;
import io.github.systemsdesignchallenger.checkout.application.CommandResult;
import io.github.systemsdesignchallenger.checkout.domain.IdempotencyKey;
import io.github.systemsdesignchallenger.checkout.domain.OwnerId;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.security.Principal;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.ObjectMapper;

@RestController
@RequestMapping("/api/v1")
public class CheckoutController {
  private final CheckoutService checkouts;
  private final ObjectMapper mapper;

  public CheckoutController(CheckoutService checkouts, ObjectMapper mapper) {
    this.checkouts = checkouts;
    this.mapper = mapper;
  }

  @PostMapping("/checkouts")
  ResponseEntity<CheckoutView> create(
      Principal principal,
      @RequestHeader("Idempotency-Key") String idempotencyKey,
      @Valid @RequestBody CreateCheckoutRequest request) {
    CommandResult result = checkouts.create(
        OwnerId.parse(principal.getName()),
        IdempotencyKey.parse(idempotencyKey),
        request.lines().stream()
            .map(line -> new CheckoutService.LineRequest(line.sku(), line.quantity()))
            .toList(),
        request.clientTotalMinor());
    return ResponseEntity.status(result.status())
        .header("Idempotent-Replay", Boolean.toString(result.replay()))
        .body(read(result.body()));
  }

  @GetMapping("/checkouts/{id}")
  CheckoutView get(Principal principal, @PathVariable UUID id) {
    return checkouts.get(OwnerId.parse(principal.getName()), id);
  }

  @PostMapping("/checkouts/{id}/cancel")
  ResponseEntity<CheckoutView> cancel(
      Principal principal,
      @PathVariable UUID id,
      @RequestHeader("Idempotency-Key") String idempotencyKey) {
    CommandResult result = checkouts.cancel(
        OwnerId.parse(principal.getName()), id, IdempotencyKey.parse(idempotencyKey));
    return ResponseEntity.status(result.status())
        .header("Idempotent-Replay", Boolean.toString(result.replay()))
        .body(read(result.body()));
  }

  @GetMapping("/ops/diagnostics")
  CheckoutService.Diagnostics diagnostics() {
    return checkouts.diagnostics();
  }

  @PostMapping("/ops/checkouts/{id}/reconcile")
  CheckoutView reconcile(@PathVariable UUID id, @Valid @RequestBody ReconcileRequest request) {
    return checkouts.reconcile(id, request.decision());
  }

  private CheckoutView read(String body) {
    try {
      return mapper.readValue(body, CheckoutView.class);
    } catch (Exception ex) {
      throw new IllegalStateException("Stored checkout response is invalid", ex);
    }
  }

  public record CreateCheckoutRequest(
      @NotEmpty @Size(max = 10) List<@Valid LineRequest> lines,
      @Min(1) Long clientTotalMinor) {}

  public record LineRequest(
      @NotBlank String sku,
      @NotNull @Min(1) @Max(20) Integer quantity) {}

  public record ReconcileRequest(@NotBlank String decision) {}
}
