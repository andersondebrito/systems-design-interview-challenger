package io.github.systemsdesignchallenger.rag.application;

import io.github.systemsdesignchallenger.rag.domain.EmbeddingVector;

public interface EmbeddingProvider {
  EmbeddingVector embed(String text);

  String model();

  String version();

  int dimension();
}
