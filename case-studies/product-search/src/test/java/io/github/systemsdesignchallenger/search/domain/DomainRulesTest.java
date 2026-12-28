package io.github.systemsdesignchallenger.search.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DomainRulesTest {
  @Test
  void rejectsInvalidIdentityQueryAndCursor() {
    assertThrows(SearchException.class, () -> Sku.parse("bad sku"));
    assertThrows(SearchException.class, () -> new SearchQuery("x".repeat(81)));
    assertThrows(SearchException.class, () -> new SearchQuery("{\"match_all\":{}}"));
    assertThrows(SearchException.class, () -> SearchCursor.parse("not-a-cursor"));
    assertThrows(SearchException.class, () -> PageLimit.parse(0));
    SearchCursor cursor = new SearchCursor("pit-1", 1.5, "prod-1");
    assertEquals(cursor, SearchCursor.parse(cursor.encode()));
  }

  @Test
  void projectionIgnoresStaleDuplicateAndTombstoneReplay() {
    assertEquals(ProjectionDecision.APPLY, ProjectionPolicy.decide(null, false, 1, false));
    assertEquals(ProjectionDecision.IGNORE_STALE, ProjectionPolicy.decide(2L, false, 1, false));
    assertEquals(ProjectionDecision.IGNORE_DUPLICATE, ProjectionPolicy.decide(2L, false, 2, false));
    assertEquals(ProjectionDecision.APPLY, ProjectionPolicy.decide(2L, false, 3, true));
    assertEquals(ProjectionDecision.IGNORE_TOMBSTONE, ProjectionPolicy.decide(3L, true, 2, false));
    assertEquals(ProjectionDecision.IGNORE_TOMBSTONE, ProjectionPolicy.decide(3L, true, 4, false));
    assertEquals(ProjectionDecision.APPLY, ProjectionPolicy.decide(3L, true, 4, true));
  }

  @Test
  void aclHidesDeletedAndCrossTenantPrivateProducts() {
    TenantId tenantA = TenantId.parse("tenant-a");
    TenantId tenantB = TenantId.parse("tenant-b");
    assertTrue(AclPolicy.canRead(tenantB, tenantA, Visibility.PUBLIC, false));
    assertFalse(AclPolicy.canRead(tenantB, tenantA, Visibility.TENANT, false));
    assertFalse(AclPolicy.canRead(tenantA, tenantA, Visibility.PUBLIC, true));
    assertTrue(AclPolicy.canEdit(tenantA, tenantA, "EDITOR"));
    assertFalse(AclPolicy.canEdit(tenantB, tenantA, "EDITOR"));
    assertFalse(AclPolicy.canEdit(tenantA, tenantA, "READER"));
  }

  @Test
  void eventAndTextCarryStudyBounds() {
    ProductEvent event = new ProductEvent(
        UUID.randomUUID(),
        "product.created",
        1,
        Instant.parse("2026-12-28T00:00:00Z"),
        "corr",
        UUID.randomUUID(),
        "tenant-a",
        1,
        false);
    assertFalse(event.deleted());
    assertTrue(new ProductEvent(
            UUID.randomUUID(),
            "product.deleted",
            1,
            Instant.parse("2026-12-28T00:00:00Z"),
            "corr",
            UUID.randomUUID(),
            "tenant-a",
            2,
            true)
        .deleted());
    assertEquals("Notebook", new ProductText(" Notebook ").value());
    assertThrows(SearchException.class, () -> new ProductText(""));
    assertThrows(SearchException.class, () -> new ProductText(null));
    assertThrows(SearchException.class, () -> new ProductText("x".repeat(121)));
    assertEquals("lined notebook", new ProductDescription(" lined notebook ").value());
    assertThrows(SearchException.class, () -> new ProductDescription(null));
    assertThrows(SearchException.class, () -> new ProductDescription(""));
    assertThrows(SearchException.class, () -> new ProductDescription("x".repeat(501)));
    assertThrows(SearchException.class, () -> new ProductEvent(
        UUID.randomUUID(), "product.created", 2, Instant.now(), "corr", UUID.randomUUID(), "tenant-a", 1, false));
    assertThrows(SearchException.class, () -> new ProductEvent(
        null, "product.created", 1, Instant.now(), "corr", UUID.randomUUID(), "tenant-a", 1, false));
    assertThrows(SearchException.class, () -> new ProductEvent(
        UUID.randomUUID(), "product.archived", 1, Instant.now(), "corr", UUID.randomUUID(), "tenant-a", 1, false));
    assertThrows(SearchException.class, () -> new ProductEvent(
        UUID.randomUUID(), "product.created", 1, Instant.now(), "corr", UUID.randomUUID(), "tenant-a", 0, false));
  }

  @Test
  void remainingIdentityAndQueryBoundsAreEnforced() {
    assertEquals("office", Category.parse("office").value());
    assertThrows(SearchException.class, () -> Category.parse("Office"));
    assertEquals("product-key-1", IdempotencyKey.parse("product-key-1").value());
    assertThrows(SearchException.class, () -> IdempotencyKey.parse("short"));
    assertEquals(Visibility.TENANT, Visibility.parse(null));
    assertEquals(Visibility.PUBLIC, Visibility.parse("PUBLIC"));
    assertThrows(SearchException.class, () -> Visibility.parse("SECRET"));
    assertEquals("", new SearchQuery(null).value());
    assertEquals("notebook", new SearchQuery(" notebook ").value());
    assertThrows(SearchException.class, () -> TenantId.parse("Tenant"));
    assertThrows(SearchException.class, () -> Username.parse("Editor"));
    assertThrows(SearchException.class, () -> Sku.parse(null));
    assertThrows(SearchException.class, () -> PageLimit.parse(51));
    assertEquals(20, PageLimit.parse(null).value());
    assertThrows(SearchException.class, () -> new SearchCursor("", 1.0, "prod-1"));
    assertThrows(SearchException.class, () -> new SearchCursor("pit-1", Double.NaN, "prod-1"));
    assertThrows(SearchException.class, () -> SearchCursor.parse(""));
    assertThrows(SearchException.class, () -> ProjectionPolicy.decide(1L, false, 0, false));
    SearchException error = new SearchException(SearchException.Kind.CONFLICT, "conflict");
    assertEquals(SearchException.Kind.CONFLICT, error.kind());
  }
}
