package io.github.systemsdesignchallenger.payment.adapters.in.web;

import io.github.systemsdesignchallenger.payment.application.IdempotentResponse;
import io.github.systemsdesignchallenger.payment.application.PaymentService;
import io.github.systemsdesignchallenger.payment.application.PaymentView;
import io.github.systemsdesignchallenger.payment.application.port.PaymentStore;
import io.github.systemsdesignchallenger.payment.domain.IdempotencyKey;
import io.github.systemsdesignchallenger.payment.domain.OwnerId;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.security.Principal;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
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
public class PaymentController {
  private final PaymentService payments;
  private final ObjectMapper mapper;

  public PaymentController(PaymentService payments, ObjectMapper mapper) {
    this.payments = payments;
    this.mapper = mapper;
  }

  @PostMapping("/payments")
  ResponseEntity<PaymentView> create(
      Principal principal,
      @RequestHeader("Idempotency-Key") String idempotencyKey,
      @Valid @RequestBody CreatePaymentRequest request) {
    IdempotentResponse result = payments.create(
        OwnerId.parse(principal.getName()),
        IdempotencyKey.parse(idempotencyKey),
        request.currency(),
        request.amountMinor());
    return ResponseEntity.status(result.status()).body(read(result.body()));
  }

  @GetMapping("/payments/{id}")
  PaymentView get(Authentication authentication, @PathVariable UUID id) {
    boolean reviewer = authentication.getAuthorities().stream()
        .anyMatch(authority -> "ROLE_REVIEWER".equals(authority.getAuthority()));
    String owner = reviewer ? "reviewer" : authentication.getName();
    return payments.get(OwnerId.parse(owner), id, reviewer);
  }

  @PostMapping("/payments/{id}/capture")
  ResponseEntity<PaymentView> capture(
      Principal principal,
      @PathVariable UUID id,
      @RequestHeader("Idempotency-Key") String idempotencyKey) {
    IdempotentResponse result = payments.capture(
        OwnerId.parse(principal.getName()), id, IdempotencyKey.parse(idempotencyKey));
    return ResponseEntity.status(result.status()).body(read(result.body()));
  }

  @PostMapping("/payments/{id}/refund")
  ResponseEntity<PaymentView> refund(
      Principal principal,
      @PathVariable UUID id,
      @RequestHeader("Idempotency-Key") String idempotencyKey,
      @Valid @RequestBody RefundRequest request) {
    IdempotentResponse result = payments.refund(
        OwnerId.parse(principal.getName()), id, IdempotencyKey.parse(idempotencyKey), request.amountMinor());
    return ResponseEntity.status(result.status()).body(read(result.body()));
  }

  @PostMapping("/webhooks/provider")
  PaymentView webhook(
      @RequestHeader("X-Webhook-Timestamp") String timestamp,
      @RequestHeader("X-Webhook-Signature") String signature,
      @RequestBody String body) {
    return payments.applyWebhook(timestamp, signature, body);
  }

  @PostMapping("/ops/payments/{id}/reconcile")
  PaymentView reconcile(@PathVariable UUID id) {
    return payments.reconcile(id);
  }

  @GetMapping("/ops/reconciliation")
  List<PaymentStore.ReconciliationRow> reconciliation() {
    return payments.reconciliationReport();
  }

  @GetMapping("/ops/diagnostics")
  PaymentService.Diagnostics diagnostics() {
    return payments.diagnostics();
  }

  private PaymentView read(String body) {
    try {
      return mapper.readValue(body, PaymentView.class);
    } catch (Exception ex) {
      throw new IllegalStateException("Stored payment response is invalid", ex);
    }
  }

  public record CreatePaymentRequest(
      @NotBlank String currency,
      @NotNull @Min(1) @Max(1_000_000) Long amountMinor) {}

  public record RefundRequest(@NotNull @Min(1) @Max(1_000_000) Long amountMinor) {}
}
