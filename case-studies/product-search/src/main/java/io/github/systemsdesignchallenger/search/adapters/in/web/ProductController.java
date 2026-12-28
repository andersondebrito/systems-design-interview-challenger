package io.github.systemsdesignchallenger.search.adapters.in.web;

import io.github.systemsdesignchallenger.search.application.CatalogService;
import io.github.systemsdesignchallenger.search.application.CatalogStore;
import io.github.systemsdesignchallenger.search.application.IndexerService;
import io.github.systemsdesignchallenger.search.application.ProductView;
import io.github.systemsdesignchallenger.search.application.ReindexService;
import io.github.systemsdesignchallenger.search.application.SearchPage;
import io.github.systemsdesignchallenger.search.application.SearchService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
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
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@SecurityRequirement(name = "basic")
public class ProductController {
  private final CatalogService catalog;
  private final SearchService search;
  private final ReindexService reindex;
  private final IndexerService indexer;
  private final CatalogStore store;

  public ProductController(
      CatalogService catalog,
      SearchService search,
      ReindexService reindex,
      IndexerService indexer,
      CatalogStore store) {
    this.catalog = catalog;
    this.search = search;
    this.reindex = reindex;
    this.indexer = indexer;
    this.store = store;
  }

  @PostMapping("/api/v1/products")
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(summary = "Create a product")
  ProductView create(
      Principal principal,
      @RequestHeader("Idempotency-Key") String idempotencyKey,
      @Valid @RequestBody CreateProductRequest request) {
    return catalog.create(
        principal.getName(),
        request.sku(),
        request.name(),
        request.description(),
        request.category(),
        request.priceCents(),
        request.visibility(),
        idempotencyKey);
  }

  @PatchMapping("/api/v1/products/{id}")
  @Operation(summary = "Update a product")
  ProductView patch(Principal principal, @PathVariable UUID id, @RequestBody PatchProductRequest request) {
    return catalog.patch(
        principal.getName(),
        id,
        request.name(),
        request.description(),
        request.category(),
        request.priceCents(),
        request.visibility());
  }

  @DeleteMapping("/api/v1/products/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(summary = "Delete a product")
  void delete(Principal principal, @PathVariable UUID id) {
    catalog.delete(principal.getName(), id);
  }

  @GetMapping("/api/v1/products/{id}")
  @Operation(summary = "Read a product from the catalog")
  ProductView get(Principal principal, @PathVariable UUID id) {
    return catalog.get(principal.getName(), id);
  }

  @GetMapping("/api/v1/search")
  @Operation(summary = "Search the derived product index")
  SearchPage search(
      Principal principal,
      @RequestParam(required = false) String q,
      @RequestParam(required = false) String category,
      @RequestParam(required = false) String cursor,
      @RequestParam(required = false) Integer limit) {
    return search.search(principal.getName(), q, category, cursor, limit);
  }

  @GetMapping("/api/v1/ops/diagnostics")
  @Operation(summary = "Inspect outbox, dead letters, and projection lag")
  ReindexService.Diagnostics diagnostics() {
    return reindex.diagnostics();
  }

  @PostMapping("/api/v1/ops/reindex")
  @Operation(summary = "Rebuild the search index and swap the alias")
  ReindexService.ReindexResult reindex() {
    return reindex.reindex();
  }

  @GetMapping("/api/v1/ops/dead-letters")
  @Operation(summary = "List indexer dead letters")
  List<CatalogStore.DeadLetter> deadLetters() {
    return store.listDeadLetters();
  }

  @PostMapping("/api/v1/ops/dead-letters/{eventId}/replay")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  @Operation(summary = "Replay one indexer dead letter")
  void replay(@PathVariable UUID eventId) {
    indexer.replay(eventId);
  }

  public record CreateProductRequest(
      @NotBlank String sku,
      @NotBlank String name,
      @NotBlank String description,
      @NotBlank String category,
      @Min(0) Integer priceCents,
      String visibility) {}

  public record PatchProductRequest(
      String name, String description, String category, Integer priceCents, String visibility) {}
}
