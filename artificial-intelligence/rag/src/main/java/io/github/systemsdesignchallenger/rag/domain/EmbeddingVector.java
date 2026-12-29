package io.github.systemsdesignchallenger.rag.domain;

import java.util.Arrays;

public final class EmbeddingVector {
  private final float[] values;

  private EmbeddingVector(float[] values) {
    this.values = values;
  }

  public static EmbeddingVector of(float[] values, int expectedDimension) {
    if (values == null) {
      throw new RagException(RagException.Kind.INVALID_REQUEST, "Vector is required");
    }
    if (expectedDimension < 1 || values.length != expectedDimension) {
      throw new RagException(RagException.Kind.INVALID_REQUEST, "Vector dimension does not match the model");
    }
    double normSq = 0;
    for (float value : values) {
      if (!Float.isFinite(value)) {
        throw new RagException(RagException.Kind.INVALID_REQUEST, "Vector values must be finite");
      }
      normSq += (double) value * value;
    }
    if (normSq == 0) {
      throw new RagException(RagException.Kind.INVALID_REQUEST, "Zero vectors are not allowed");
    }
    return new EmbeddingVector(Arrays.copyOf(values, values.length));
  }

  public float[] values() {
    return Arrays.copyOf(values, values.length);
  }

  public int dimension() {
    return values.length;
  }

  public String toPgLiteral() {
    StringBuilder builder = new StringBuilder("[");
    for (int i = 0; i < values.length; i++) {
      if (i > 0) {
        builder.append(',');
      }
      builder.append(values[i]);
    }
    return builder.append(']').toString();
  }
}
