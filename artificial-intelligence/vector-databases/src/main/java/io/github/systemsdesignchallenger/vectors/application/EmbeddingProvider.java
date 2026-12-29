package io.github.systemsdesignchallenger.vectors.application;

import io.github.systemsdesignchallenger.vectors.domain.EmbeddingVector;

public interface EmbeddingProvider {
  EmbeddingVector embed(String text);

  String model();

  String version();

  int dimension();
}
