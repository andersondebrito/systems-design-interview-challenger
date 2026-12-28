package io.github.systemsdesignchallenger.urlshortener.adapters.in.web;

import io.github.systemsdesignchallenger.urlshortener.application.LinkPage;
import io.github.systemsdesignchallenger.urlshortener.application.LinkService;
import io.github.systemsdesignchallenger.urlshortener.application.LinkView;
import io.github.systemsdesignchallenger.urlshortener.domain.OwnerId;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.security.Principal;
import java.time.Instant;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/links")
@SecurityRequirement(name = "basic")
public class LinkController {
  private final LinkService links;

  public LinkController(LinkService links) {
    this.links = links;
  }

  @PostMapping
  @Operation(summary = "Create a short link")
  ResponseEntity<LinkView> create(
      Principal principal,
      @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
      @Valid @RequestBody CreateLinkRequest request) {
    LinkView created = links.create(
        OwnerId.parse(principal.getName()),
        request.destination(),
        request.alias(),
        request.expiresAt(),
        idempotencyKey);
    return ResponseEntity.created(URI.create("/api/v1/links/" + created.code())).body(created);
  }

  @GetMapping
  @Operation(summary = "List the caller's links with keyset pagination")
  LinkPage list(
      Principal principal,
      @RequestParam(required = false) String cursor,
      @RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit) {
    return links.list(OwnerId.parse(principal.getName()), cursor, limit);
  }

  @PutMapping("/{code}")
  @Operation(summary = "Replace a mutable destination")
  LinkView update(
      Principal principal,
      @PathVariable String code,
      @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) String ifMatch,
      @Valid @RequestBody UpdateLinkRequest request) {
    Long version = parseVersion(ifMatch);
    return links.update(
        OwnerId.parse(principal.getName()),
        code,
        request.destination(),
        request.expiresAt(),
        request.expiresAt() != null,
        version);
  }

  @DeleteMapping("/{code}")
  @Operation(summary = "Retire a link and invalidate its cache entry")
  ResponseEntity<Void> retire(Principal principal, @PathVariable String code) {
    links.retire(OwnerId.parse(principal.getName()), code);
    return ResponseEntity.noContent().build();
  }

  private static Long parseVersion(String ifMatch) {
    if (ifMatch == null || ifMatch.isBlank()) {
      return null;
    }
    String raw = ifMatch.replace("\"", "").trim();
    try {
      return Long.parseLong(raw);
    } catch (NumberFormatException ex) {
      return null;
    }
  }

  public record CreateLinkRequest(
      @NotBlank @Size(max = 2048) String destination,
      @Size(max = 32) String alias,
      Instant expiresAt) {}

  public record UpdateLinkRequest(
      @NotBlank @Size(max = 2048) String destination,
      Instant expiresAt) {}
}
