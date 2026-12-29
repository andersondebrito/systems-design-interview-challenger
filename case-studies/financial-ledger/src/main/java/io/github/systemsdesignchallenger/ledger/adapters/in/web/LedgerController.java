package io.github.systemsdesignchallenger.ledger.adapters.in.web;

import io.github.systemsdesignchallenger.ledger.application.IdempotentResponse;
import io.github.systemsdesignchallenger.ledger.application.LedgerService;
import io.github.systemsdesignchallenger.ledger.application.LedgerView;
import io.github.systemsdesignchallenger.ledger.application.port.LedgerStore;
import io.github.systemsdesignchallenger.ledger.domain.AccountId;
import io.github.systemsdesignchallenger.ledger.domain.ActorId;
import io.github.systemsdesignchallenger.ledger.domain.IdempotencyKey;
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
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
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
public class LedgerController {
  private final LedgerService ledger;
  private final ObjectMapper mapper;

  public LedgerController(LedgerService ledger, ObjectMapper mapper) {
    this.ledger = ledger;
    this.mapper = mapper;
  }

  @PostMapping("/journals")
  ResponseEntity<LedgerView.JournalView> post(
      Principal principal,
      @RequestHeader("Idempotency-Key") String idempotencyKey,
      @Valid @RequestBody PostJournalRequest request) {
    IdempotentResponse result = ledger.post(
        ActorId.parse(principal.getName()),
        IdempotencyKey.parse(idempotencyKey),
        request.sourceId(),
        request.currency(),
        request.entries().stream()
            .map(entry -> new LedgerService.LineRequest(entry.accountId(), entry.amountMinor()))
            .toList());
    return ResponseEntity.status(result.status()).body(read(result.body(), LedgerView.JournalView.class));
  }

  @PostMapping("/journals/{id}/reverse")
  ResponseEntity<LedgerView.JournalView> reverse(
      Principal principal,
      @PathVariable UUID id,
      @RequestHeader("Idempotency-Key") String idempotencyKey) {
    IdempotentResponse result = ledger.reverse(
        ActorId.parse(principal.getName()), IdempotencyKey.parse(idempotencyKey), id);
    return ResponseEntity.status(result.status()).body(read(result.body(), LedgerView.JournalView.class));
  }

  @GetMapping("/accounts/{id}/balance")
  LedgerView.BalanceView balance(Authentication authentication, @PathVariable String id) {
    return ledger.balance(ActorId.parse(authentication.getName()), AccountId.parse(id), auditor(authentication));
  }

  @GetMapping("/accounts/{id}/entries")
  LedgerView.EntryPage entries(
      Authentication authentication,
      @PathVariable String id,
      @RequestParam(required = false) String cursor,
      @RequestParam(required = false) Integer limit) {
    return ledger.entries(
        ActorId.parse(authentication.getName()), AccountId.parse(id), cursor, limit, auditor(authentication));
  }

  @GetMapping("/ops/reconciliation")
  List<LedgerStore.ReconciliationRow> reconciliation() {
    return ledger.reconciliation();
  }

  @GetMapping("/ops/diagnostics")
  LedgerService.Diagnostics diagnostics() {
    return ledger.diagnostics();
  }

  private static boolean auditor(Authentication authentication) {
    return authentication.getAuthorities().stream()
        .anyMatch(authority -> "ROLE_AUDITOR".equals(authority.getAuthority()));
  }

  private <T> T read(String body, Class<T> type) {
    try {
      return mapper.readValue(body, type);
    } catch (Exception ex) {
      throw new IllegalStateException("Stored ledger response is invalid", ex);
    }
  }

  public record PostJournalRequest(
      @NotBlank String sourceId,
      @NotBlank String currency,
      @NotEmpty @Size(min = 2, max = 8) List<@Valid EntryRequest> entries) {}

  public record EntryRequest(
      @NotBlank String accountId,
      @NotNull @Min(-1_000_000) @Max(1_000_000) Long amountMinor) {}
}
