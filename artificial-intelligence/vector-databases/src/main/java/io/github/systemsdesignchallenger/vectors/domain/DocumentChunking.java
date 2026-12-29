package io.github.systemsdesignchallenger.vectors.domain;

import java.util.ArrayList;
import java.util.List;

public final class DocumentChunking {
  public static final int MAX_CHUNK = 240;
  public static final int MAX_CHUNKS = 8;

  private DocumentChunking() {}

  public static List<String> split(String body) {
    String text = RetrievalBounds.requireText(body, 2000);
    List<String> chunks = new ArrayList<>();
    String remaining = text.trim();
    while (!remaining.isEmpty()) {
      if (chunks.size() == MAX_CHUNKS) {
        throw new VectorException(VectorException.Kind.INVALID_REQUEST, "Document produces too many chunks");
      }
      if (remaining.length() <= MAX_CHUNK) {
        chunks.add(remaining);
        break;
      }
      int splitAt = remaining.lastIndexOf(' ', MAX_CHUNK);
      if (splitAt < 1) {
        splitAt = MAX_CHUNK;
      }
      chunks.add(remaining.substring(0, splitAt).trim());
      remaining = remaining.substring(splitAt).trim();
    }
    if (chunks.isEmpty()) {
      throw new VectorException(VectorException.Kind.INVALID_REQUEST, "Document body is empty");
    }
    return List.copyOf(chunks);
  }
}
