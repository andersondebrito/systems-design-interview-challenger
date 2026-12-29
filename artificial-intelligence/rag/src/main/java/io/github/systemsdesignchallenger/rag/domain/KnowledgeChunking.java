package io.github.systemsdesignchallenger.rag.domain;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class KnowledgeChunking {
  private KnowledgeChunking() {}

  public static List<String> split(String body, int maxChars, int maxChunks) {
    String text = RagBounds.requireText(body, 2000);
    if (maxChars < 32 || maxChunks < 1) {
      throw new RagException(RagException.Kind.INVALID_REQUEST, "Chunking bounds are invalid");
    }
    List<String> chunks = new ArrayList<>();
    String remaining = text.trim();
    while (!remaining.isEmpty()) {
      if (chunks.size() == maxChunks) {
        throw new RagException(RagException.Kind.INVALID_REQUEST, "Document produces too many chunks");
      }
      if (remaining.length() <= maxChars) {
        chunks.add(remaining);
        break;
      }
      int splitAt = remaining.lastIndexOf(' ', maxChars);
      if (splitAt < 1) {
        splitAt = maxChars;
      }
      chunks.add(remaining.substring(0, splitAt).trim());
      remaining = remaining.substring(splitAt).trim();
    }
    if (chunks.isEmpty()) {
      throw new RagException(RagException.Kind.INVALID_REQUEST, "Document body is empty");
    }
    return List.copyOf(chunks);
  }

  public static UUID stableChunkId(String tenantId, String sourceId, long version, int ordinal) {
    String key = tenantId + ":" + sourceId + ":" + version + ":" + ordinal;
    return UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8));
  }

  public static String location(String sourceId, int ordinal) {
    return sourceId + "#" + ordinal;
  }

  public static int estimatedTokens(String text, int charsPerToken) {
    if (charsPerToken < 1) {
      throw new RagException(RagException.Kind.INVALID_REQUEST, "charsPerToken is invalid");
    }
    if (text == null || text.isEmpty()) {
      return 0;
    }
    return (text.length() + charsPerToken - 1) / charsPerToken;
  }
}
