package io.github.systemsdesignchallenger.vectors.application;

import io.github.systemsdesignchallenger.vectors.domain.EmbeddingVector;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

public final class LocalFixtureEmbeddingProvider implements EmbeddingProvider {
  public static final String MODEL = "local-fixture";
  public static final String VERSION = "1";
  public static final int DIMENSION = 8;

  @Override
  public EmbeddingVector embed(String text) {
    float[] values = new float[DIMENSION];
    String normalized = text == null ? "" : text.toLowerCase(Locale.ROOT);
    if (normalized.contains("axis0") || normalized.contains("east")) {
      values[0] += 1f;
    }
    if (normalized.contains("axis1") || normalized.contains("north")) {
      values[1] += 1f;
    }
    if (normalized.contains("axis2")) {
      values[2] += 1f;
    }
    String[] tokens = normalized.split("[^a-z0-9]+");
    for (String token : tokens) {
      if (token.isBlank()) {
        continue;
      }
      int bucket = Math.floorMod(hash(token), DIMENSION);
      values[bucket] += 0.25f;
    }
    double norm = 0;
    for (float value : values) {
      norm += (double) value * value;
    }
    if (norm == 0) {
      values[DIMENSION - 1] = 1f;
    } else {
      float scale = (float) (1.0 / Math.sqrt(norm));
      for (int i = 0; i < values.length; i++) {
        values[i] *= scale;
      }
    }
    return EmbeddingVector.of(values, DIMENSION);
  }

  @Override
  public String model() {
    return MODEL;
  }

  @Override
  public String version() {
    return VERSION;
  }

  @Override
  public int dimension() {
    return DIMENSION;
  }

  private static int hash(String token) {
    int hash = 0;
    for (byte value : token.getBytes(StandardCharsets.UTF_8)) {
      hash = 31 * hash + (value & 0xff);
    }
    return hash;
  }
}
