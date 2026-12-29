package io.github.systemsdesignchallenger.rag.adapters.in.web;

import io.github.systemsdesignchallenger.rag.adapters.in.security.TenantDirectory;
import io.github.systemsdesignchallenger.rag.application.AskService;
import io.github.systemsdesignchallenger.rag.application.RagView;
import io.github.systemsdesignchallenger.rag.domain.ActorId;
import io.github.systemsdesignchallenger.rag.domain.TenantId;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.security.Principal;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class RagController {
  private final AskService asks;
  private final TenantDirectory tenants;

  public RagController(AskService asks, TenantDirectory tenants) {
    this.asks = asks;
    this.tenants = tenants;
  }

  @PostMapping("/api/v1/knowledge/documents")
  @ResponseStatus(HttpStatus.CREATED)
  RagView.DocumentView create(@Valid @RequestBody CreateDocumentRequest request, Principal principal) {
    return asks.create(
        tenant(principal),
        actor(principal),
        role(principal),
        request.sourceId(),
        request.title(),
        request.body(),
        request.acl());
  }

  @DeleteMapping("/api/v1/knowledge/documents/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void delete(@PathVariable UUID id, Principal principal) {
    asks.delete(tenant(principal), actor(principal), role(principal), id);
  }

  @PatchMapping("/api/v1/knowledge/documents/{id}/acl")
  RagView.DocumentView replaceAcl(
      @PathVariable UUID id, @Valid @RequestBody AclRequest request, Principal principal) {
    return asks.replaceAcl(tenant(principal), actor(principal), role(principal), id, request.acl());
  }

  @PostMapping("/api/v1/ask")
  RagView.AskResponse ask(@Valid @RequestBody AskRequest request, Principal principal) {
    return asks.ask(tenant(principal), actor(principal), request.query(), request.topK());
  }

  @GetMapping("/api/v1/ops/diagnostics")
  RagView.DiagnosticsResponse diagnostics() {
    return asks.diagnostics();
  }

  private TenantId tenant(Principal principal) {
    return tenants.tenantOf(principal.getName());
  }

  private ActorId actor(Principal principal) {
    return ActorId.parse(principal.getName());
  }

  private String role(Principal principal) {
    return tenants.roleOf(principal.getName());
  }

  public record CreateDocumentRequest(
      @NotBlank @Size(max = 64) String sourceId,
      @NotBlank @Size(max = 80) String title,
      @NotBlank @Size(max = 2000) String body,
      @NotEmpty @Size(max = 8) List<String> acl) {}

  public record AclRequest(@NotEmpty @Size(max = 8) List<String> acl) {}

  public record AskRequest(@NotBlank @Size(max = 500) String query, Integer topK) {}
}
