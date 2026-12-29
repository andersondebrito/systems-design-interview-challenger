package io.github.systemsdesignchallenger.rag.application;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.systemsdesignchallenger.rag.domain.EmbeddingVector;
import org.junit.jupiter.api.Test;

class LocalFixtureEmbeddingProviderTest {
  @Test
  void fixtureIsDeterministicAndNotClaimedAsSemantic() {
    LocalFixtureEmbeddingProvider provider = new LocalFixtureEmbeddingProvider();
    EmbeddingVector first = provider.embed("east axis0 synthetic");
    EmbeddingVector second = provider.embed("east axis0 synthetic");
    assertArrayEquals(first.values(), second.values());
    assertEquals(8, first.dimension());
    assertEquals("local-fixture", provider.model());
    assertEquals("1", provider.version());
  }
}
