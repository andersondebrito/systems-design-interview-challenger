package io.github.systemsdesignchallenger.vectors.domain;

public final class VectorMath {
  private VectorMath() {}

  public static double cosine(EmbeddingVector left, EmbeddingVector right) {
    if (left.dimension() != right.dimension()) {
      throw new VectorException(VectorException.Kind.INVALID_REQUEST, "Cannot compare embeddings of different dimensions");
    }
    float[] a = left.values();
    float[] b = right.values();
    double dot = 0;
    double na = 0;
    double nb = 0;
    for (int i = 0; i < a.length; i++) {
      dot += (double) a[i] * b[i];
      na += (double) a[i] * a[i];
      nb += (double) b[i] * b[i];
    }
    double denom = Math.sqrt(na) * Math.sqrt(nb);
    if (!Double.isFinite(dot) || !Double.isFinite(denom) || denom == 0) {
      throw new VectorException(VectorException.Kind.INVALID_REQUEST, "Cosine is undefined for the given vectors");
    }
    return dot / denom;
  }

  public static void requireCompatible(String model, String version, int dimension, String expectedModel, String expectedVersion, int expectedDimension) {
    if (model == null || version == null) {
      throw new VectorException(VectorException.Kind.INVALID_REQUEST, "Embedding model and version are required");
    }
    if (!model.equals(expectedModel) || !version.equals(expectedVersion) || dimension != expectedDimension) {
      throw new VectorException(
          VectorException.Kind.INVALID_REQUEST, "Embeddings from incompatible models cannot be compared");
    }
  }
}
