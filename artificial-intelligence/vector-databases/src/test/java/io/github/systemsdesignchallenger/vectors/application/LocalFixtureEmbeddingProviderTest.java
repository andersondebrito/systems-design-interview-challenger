package io.github.systemsdesignchallenger.vectors.application;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.systemsdesignchallenger.vectors.domain.EmbeddingVector;
import io.github.systemsdesignchallenger.vectors.domain.VectorMath;
import org.junit.jupiter.api.Test;

class LocalFixtureEmbeddingProviderTest {
  @Test
  void fixtureIsDeterministicAndNotClaimedAsSemantic() {
    LocalFixtureEmbeddingProvider provider = new LocalFixtureEmbeddingProvider();
    EmbeddingVector first = provider.embed("east axis0 synthetic");
    EmbeddingVector second = provider.embed("east axis0 synthetic");
    EmbeddingVector north = provider.embed("north axis1 synthetic");
    assertArrayEquals(first.values(), second.values());
    assertEquals(8, first.dimension());
    assertEquals("local-fixture", provider.model());
    assertTrue(VectorMath.cosine(first, first) > VectorMath.cosine(first, north));
  }
}
