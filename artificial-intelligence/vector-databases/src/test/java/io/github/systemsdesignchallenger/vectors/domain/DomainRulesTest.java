package io.github.systemsdesignchallenger.vectors.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class DomainRulesTest {
  @Test
  void cosineRequiresMatchingFiniteNonZeroVectors() {
    EmbeddingVector east = EmbeddingVector.of(new float[] {1, 0, 0, 0, 0, 0, 0, 0}, 8);
    EmbeddingVector north = EmbeddingVector.of(new float[] {0, 1, 0, 0, 0, 0, 0, 0}, 8);
    EmbeddingVector nearEast = EmbeddingVector.of(new float[] {0.9f, 0.1f, 0, 0, 0, 0, 0, 0}, 8);
    assertEquals(1.0, VectorMath.cosine(east, east), 1e-6);
    assertTrue(VectorMath.cosine(east, nearEast) > VectorMath.cosine(east, north));
    assertThrows(VectorException.class, () -> EmbeddingVector.of(new float[] {1, 0}, 8));
    assertThrows(VectorException.class, () -> EmbeddingVector.of(new float[] {0, 0, 0, 0, 0, 0, 0, 0}, 8));
    assertThrows(
        VectorException.class, () -> EmbeddingVector.of(new float[] {Float.NaN, 0, 0, 0, 0, 0, 0, 1}, 8));
    assertThrows(
        VectorException.class, () -> EmbeddingVector.of(new float[] {Float.POSITIVE_INFINITY, 0, 0, 0, 0, 0, 0, 1}, 8));
    assertThrows(
        VectorException.class,
        () -> VectorMath.requireCompatible("other", "1", 8, "local-fixture", "1", 8));
  }

  @Test
  void rrfFusesRanksAndBreaksTiesById() {
    List<String> fused = ReciprocalRankFusion.fuse(List.of("b", "a"), List.of("a", "c"), 60, 3);
    assertEquals(List.of("a", "b", "c"), fused);
    List<String> tied = ReciprocalRankFusion.fuse(List.of("doc-b"), List.of("doc-a"), 60, 2);
    assertEquals(List.of("doc-a", "doc-b"), tied);
    assertThrows(VectorException.class, () -> ReciprocalRankFusion.fuse(List.of("a"), List.of("b"), 0, 1));
  }

  @Test
  void recallAtKUsesTheRelevantSet() {
    assertEquals(0.5, RecallAtK.compute(List.of("a", "x", "b"), Set.of("a", "b"), 2), 1e-9);
    assertEquals(1.0, RecallAtK.compute(List.of("b", "a"), Set.of("a", "b"), 2), 1e-9);
    assertThrows(VectorException.class, () -> RecallAtK.compute(List.of("a"), Set.of(), 1));
  }

  @Test
  void boundsAclAndDeletionRules() {
    assertEquals(3, RetrievalBounds.requireTopK(3, 20));
    assertThrows(VectorException.class, () -> RetrievalBounds.requireTopK(21, 20));
    assertEquals("hybrid", RetrievalBounds.requireMode("hybrid"));
    assertThrows(VectorException.class, () -> RetrievalBounds.requireMode("semantic"));
    RetrievalBounds.requireAcl(List.of("reader-north"));
    assertThrows(VectorException.class, () -> RetrievalBounds.requireAcl(List.of()));
    assertTrue(AccessRules.canRead("reader-north", List.of("reader-north"), false));
    assertFalse(AccessRules.canRead("reader-north", List.of("reader-north"), true));
    assertFalse(AccessRules.canRead("reader-south", List.of("reader-north"), false));
    assertTrue(AccessRules.canWrite("OWNER"));
    assertFalse(AccessRules.canWrite("READER"));
    assertEquals(List.of("short body"), DocumentChunking.split("short body"));
    TenantId.parse("tenant-north");
    ActorId.parse("reader-north");
    assertThrows(VectorException.class, () -> TenantId.parse("Tenant North"));
  }

  @Test
  void remainingDomainGuardsAreExercised() {
    EmbeddingVector vector = EmbeddingVector.of(new float[] {1, 0, 0, 0, 0, 0, 0, 0}, 8);
    assertEquals(8, vector.dimension());
    assertEquals("[1.0,0.0,0.0,0.0,0.0,0.0,0.0,0.0]", vector.toPgLiteral());
    assertEquals(1f, vector.values()[0]);
    assertThrows(VectorException.class, () -> EmbeddingVector.of(null, 8));
    assertThrows(VectorException.class, () -> EmbeddingVector.of(new float[] {1, 0, 0, 0, 0, 0, 0, 0}, 0));
    EmbeddingVector other = EmbeddingVector.of(new float[] {0, 1}, 2);
    assertThrows(VectorException.class, () -> VectorMath.cosine(vector, other));
    VectorMath.requireCompatible("local-fixture", "1", 8, "local-fixture", "1", 8);
    assertThrows(VectorException.class, () -> VectorMath.requireCompatible(null, "1", 8, "local-fixture", "1", 8));
    AccessRules.requireWrite("ADMIN");
    assertThrows(VectorException.class, () -> AccessRules.requireWrite("READER"));
    assertTrue(AccessRules.canDelete("ADMIN", "admin-north", "owner-north"));
    assertTrue(AccessRules.canDelete("OWNER", "owner-north", "owner-north"));
    assertFalse(AccessRules.canDelete("OWNER", "owner-north", "admin-north"));
    assertEquals("exact", RetrievalBounds.requireMode(null));
    assertEquals("ann", RetrievalBounds.requireMode("ann"));
    assertEquals("east", RetrievalBounds.requireText("east", 10));
    assertThrows(VectorException.class, () -> RetrievalBounds.requireText(" ", 10));
    assertEquals("doc-east", RetrievalBounds.requireSourceId("doc-east"));
    assertThrows(VectorException.class, () -> RetrievalBounds.requireSourceId("Doc East"));
    assertThrows(VectorException.class, () -> RetrievalBounds.requireAcl(List.of("Bad Actor")));
    assertThrows(VectorException.class, () -> ActorId.parse(""));
    String longBody = "word ".repeat(80).trim();
    assertTrue(DocumentChunking.split(longBody).size() > 1);
    assertThrows(VectorException.class, () -> DocumentChunking.split("x".repeat(2000)));
    assertEquals(List.of("a"), ReciprocalRankFusion.fuse(null, List.of("a"), 60, 1));
    assertThrows(VectorException.class, () -> ReciprocalRankFusion.fuse(List.of(" "), List.of("a"), 60, 1));
    assertEquals(0.0, RecallAtK.compute(null, Set.of("a"), 1), 1e-9);
    assertThrows(VectorException.class, () -> RecallAtK.compute(List.of("a"), Set.of("a"), 0));
  }
}
