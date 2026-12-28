package io.github.systemsdesignchallenger.search.application;

import io.github.systemsdesignchallenger.search.domain.AclPolicy;
import io.github.systemsdesignchallenger.search.domain.Category;
import io.github.systemsdesignchallenger.search.domain.IdempotencyKey;
import io.github.systemsdesignchallenger.search.domain.ProductDescription;
import io.github.systemsdesignchallenger.search.domain.ProductEvent;
import io.github.systemsdesignchallenger.search.domain.ProductText;
import io.github.systemsdesignchallenger.search.domain.SearchException;
import io.github.systemsdesignchallenger.search.domain.Sku;
import io.github.systemsdesignchallenger.search.domain.TenantId;
import io.github.systemsdesignchallenger.search.domain.Username;
import io.github.systemsdesignchallenger.search.domain.Visibility;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import tools.jackson.databind.ObjectMapper;

public final class CatalogService {
  private static final Logger log = LoggerFactory.getLogger(CatalogService.class);

  private final CatalogStore store;
  private final UnitOfWork unitOfWork;
  private final Clock clock;
  private final ObjectMapper mapper;
  private final SearchMetrics metrics;

  public CatalogService(
      CatalogStore store, UnitOfWork unitOfWork, Clock clock, ObjectMapper mapper, SearchMetrics metrics) {
    this.store = store;
    this.unitOfWork = unitOfWork;
    this.clock = clock;
    this.mapper = mapper;
    this.metrics = metrics;
  }

  public Account requireAccount(String username) {
    Username.parse(username);
    return store.findAccount(username)
        .orElseThrow(() -> new SearchException(SearchException.Kind.FORBIDDEN, "Account is unknown"));
  }

  public ProductView create(
      String username,
      String skuRaw,
      String nameRaw,
      String descriptionRaw,
      String categoryRaw,
      Integer priceCents,
      String visibilityRaw,
      String idempotencyRaw) {
    Account account = requireEditor(username);
    Sku sku = Sku.parse(skuRaw);
    ProductText name = new ProductText(nameRaw);
    ProductDescription description = new ProductDescription(descriptionRaw);
    Category category = Category.parse(categoryRaw);
    Visibility visibility = Visibility.parse(visibilityRaw);
    IdempotencyKey key = IdempotencyKey.parse(idempotencyRaw);
    if (priceCents == null || priceCents < 0) {
      throw new SearchException(SearchException.Kind.INVALID_REQUEST, "Price is invalid");
    }
    String hash = hash(sku.value(), name.value(), description.value(), category.value(), priceCents, visibility.name());
    return unitOfWork.call(() -> store.findIdempotency(account.tenantId(), key.value())
        .map(existing -> {
          if (!existing.requestHash().equals(hash)) {
            throw new SearchException(SearchException.Kind.CONFLICT, "Idempotency key reused with different content");
          }
          metrics.record("create", "replay");
          return view(requireProduct(existing.productId()));
        })
        .orElseGet(() -> {
          if (store.findBySku(account.tenantId(), sku.value()).isPresent()) {
            throw new SearchException(SearchException.Kind.CONFLICT, "SKU already exists");
          }
          Instant now = clock.instant();
          CatalogStore.StoredProduct product = new CatalogStore.StoredProduct(
              UUID.randomUUID(),
              account.tenantId(),
              sku.value(),
              name.value(),
              description.value(),
              category.value(),
              priceCents,
              visibility.name(),
              1,
              null,
              now,
              now);
          store.insertProduct(product);
          store.insertIdempotency(account.tenantId(), key.value(), product.id(), hash);
          writeEvent("product.created", product, false, now);
          metrics.record("create", "accepted");
          log.info("Accepted product id={} tenant={} version={}", product.id(), product.tenantId(), product.version());
          return view(product);
        }));
  }

  public ProductView patch(
      String username,
      UUID id,
      String nameRaw,
      String descriptionRaw,
      String categoryRaw,
      Integer priceCents,
      String visibilityRaw) {
    Account account = requireEditor(username);
    return unitOfWork.call(() -> {
      CatalogStore.StoredProduct current = requireOwned(account, id);
      String name = nameRaw == null ? current.name() : new ProductText(nameRaw).value();
      String description = descriptionRaw == null ? current.description() : new ProductDescription(descriptionRaw).value();
      String category = categoryRaw == null ? current.category() : Category.parse(categoryRaw).value();
      int price = priceCents == null ? current.priceCents() : priceCents;
      if (price < 0) {
        throw new SearchException(SearchException.Kind.INVALID_REQUEST, "Price is invalid");
      }
      String visibility = visibilityRaw == null ? current.visibility() : Visibility.parse(visibilityRaw).name();
      Instant now = clock.instant();
      CatalogStore.StoredProduct updated = new CatalogStore.StoredProduct(
          current.id(),
          current.tenantId(),
          current.sku(),
          name,
          description,
          category,
          price,
          visibility,
          current.version() + 1,
          null,
          current.createdAt(),
          now);
      store.updateProduct(updated);
      writeEvent("product.updated", updated, false, now);
      metrics.record("patch", "accepted");
      return view(updated);
    });
  }

  public void delete(String username, UUID id) {
    Account account = requireEditor(username);
    unitOfWork.call(() -> {
      CatalogStore.StoredProduct current = requireOwned(account, id);
      Instant now = clock.instant();
      CatalogStore.StoredProduct deleted = new CatalogStore.StoredProduct(
          current.id(),
          current.tenantId(),
          current.sku(),
          current.name(),
          current.description(),
          current.category(),
          current.priceCents(),
          current.visibility(),
          current.version() + 1,
          now,
          current.createdAt(),
          now);
      store.updateProduct(deleted);
      writeEvent("product.deleted", deleted, true, now);
      metrics.record("delete", "accepted");
      return null;
    });
  }

  public ProductView get(String username, UUID id) {
    Account account = requireAccount(username);
    CatalogStore.StoredProduct product = store.findProduct(id)
        .orElseThrow(() -> new SearchException(SearchException.Kind.NOT_FOUND, "Product not found"));
    if (!AclPolicy.canRead(
        TenantId.parse(account.tenantId()),
        TenantId.parse(product.tenantId()),
        Visibility.parse(product.visibility()),
        product.deletedAt() != null)) {
      throw new SearchException(SearchException.Kind.NOT_FOUND, "Product not found");
    }
    return view(product);
  }

  public static int statusOf(SearchException ex) {
    return switch (ex.kind()) {
      case INVALID_REQUEST -> 400;
      case FORBIDDEN -> 403;
      case NOT_FOUND -> 404;
      case CONFLICT -> 409;
      case UNAVAILABLE -> 503;
    };
  }

  private Account requireEditor(String username) {
    Account account = requireAccount(username);
    if (!"EDITOR".equals(account.role())) {
      throw new SearchException(SearchException.Kind.FORBIDDEN, "Editor role is required");
    }
    return account;
  }

  private CatalogStore.StoredProduct requireOwned(Account account, UUID id) {
    CatalogStore.StoredProduct product = requireProduct(id);
    if (product.deletedAt() != null
        || !AclPolicy.canEdit(TenantId.parse(account.tenantId()), TenantId.parse(product.tenantId()), account.role())) {
      throw new SearchException(SearchException.Kind.NOT_FOUND, "Product not found");
    }
    return product;
  }

  private CatalogStore.StoredProduct requireProduct(UUID id) {
    return store.findProduct(id)
        .orElseThrow(() -> new SearchException(SearchException.Kind.NOT_FOUND, "Product not found"));
  }

  private void writeEvent(String type, CatalogStore.StoredProduct product, boolean tombstone, Instant now) {
    ProductEvent event = new ProductEvent(
        UUID.randomUUID(),
        type,
        1,
        now,
        correlationId(),
        product.id(),
        product.tenantId(),
        product.version(),
        tombstone);
    store.insertOutbox(event, mapper.writeValueAsString(event));
  }

  private static ProductView view(CatalogStore.StoredProduct product) {
    return new ProductView(
        product.id(),
        product.tenantId(),
        product.sku(),
        product.name(),
        product.description(),
        product.category(),
        product.priceCents(),
        product.visibility(),
        product.version(),
        product.updatedAt());
  }

  private static String hash(Object... parts) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      for (Object part : parts) {
        digest.update(String.valueOf(part).getBytes(StandardCharsets.UTF_8));
        digest.update((byte) 0);
      }
      return HexFormat.of().formatHex(digest.digest());
    } catch (Exception ex) {
      throw new IllegalStateException("Hash failed", ex);
    }
  }

  private static String correlationId() {
    String current = MDC.get("correlationId");
    return current == null ? UUID.randomUUID().toString() : current;
  }
}
