package io.github.systemsdesignchallenger.vectors.adapters.in.web;

import io.github.systemsdesignchallenger.vectors.adapters.in.security.TenantDirectory;
import io.github.systemsdesignchallenger.vectors.application.DocumentService;
import io.github.systemsdesignchallenger.vectors.application.VectorView;
import io.github.systemsdesignchallenger.vectors.domain.ActorId;
import io.github.systemsdesignchallenger.vectors.domain.TenantId;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.security.Principal;
import java.util.List;
import java.util.Map;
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
public class VectorController {
  private final DocumentService documents;
  private final TenantDirectory tenants;

  public VectorController(DocumentService documents, TenantDirectory tenants) {
    this.documents = documents;
    this.tenants = tenants;
  }

  @PostMapping("/api/v1/documents")
  @ResponseStatus(HttpStatus.CREATED)
  VectorView.DocumentView create(@Valid @RequestBody CreateDocumentRequest request, Principal principal) {
    return documents.create(
        tenant(principal),
        actor(principal),
        role(principal),
        request.sourceId(),
        request.title(),
        request.body(),
        request.acl(),
        request.vector(),
        request.embeddingModel(),
        request.embeddingVersion());
  }

  @DeleteMapping("/api/v1/documents/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void delete(@PathVariable UUID id, Principal principal) {
    documents.delete(tenant(principal), actor(principal), role(principal), id);
  }

  @PatchMapping("/api/v1/documents/{id}/acl")
  VectorView.DocumentView replaceAcl(
      @PathVariable UUID id, @Valid @RequestBody AclRequest request, Principal principal) {
    return documents.replaceAcl(tenant(principal), actor(principal), role(principal), id, request.acl());
  }

  @PostMapping("/api/v1/retrieval/query")
  VectorView.QueryResponse query(@Valid @RequestBody QueryRequest request, Principal principal) {
    return documents.query(
        tenant(principal),
        actor(principal),
        request.text(),
        request.vector(),
        request.topK(),
        request.mode(),
        request.embeddingModel(),
        request.embeddingVersion());
  }

  @GetMapping("/api/v1/ops/diagnostics")
  VectorView.DiagnosticsResponse diagnostics() {
    return documents.diagnostics();
  }

  @PostMapping("/api/v1/ops/reembed")
  Map<String, Integer> reembed() {
    return Map.of("updatedChunks", documents.reembed());
  }

  @PostMapping("/api/v1/ops/rebuild-index")
  Map<String, String> rebuild() {
    documents.rebuildIndex();
    return Map.of("status", "rebuilt");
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
      @NotEmpty @Size(max = 8) List<String> acl,
      float[] vector,
      String embeddingModel,
      String embeddingVersion) {}

  public record AclRequest(@NotEmpty @Size(max = 8) List<String> acl) {}

  public record QueryRequest(
      @Size(max = 2000) String text,
      float[] vector,
      Integer topK,
      String mode,
      String embeddingModel,
      String embeddingVersion) {}
}
