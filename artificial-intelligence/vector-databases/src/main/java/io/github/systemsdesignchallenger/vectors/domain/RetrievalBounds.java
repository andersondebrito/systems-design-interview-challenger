package io.github.systemsdesignchallenger.vectors.domain;

import java.util.List;

public final class RetrievalBounds {
  private RetrievalBounds() {}

  public static int requireTopK(Integer topK, int maxTopK) {
    if (topK == null || topK < 1 || topK > maxTopK) {
      throw new VectorException(VectorException.Kind.INVALID_REQUEST, "topK is out of bounds");
    }
    return topK;
  }

  public static String requireMode(String mode) {
    if (mode == null || mode.isBlank() || "exact".equals(mode)) {
      return "exact";
    }
    if ("hybrid".equals(mode) || "ann".equals(mode)) {
      return mode;
    }
    throw new VectorException(VectorException.Kind.INVALID_REQUEST, "Retrieval mode is invalid");
  }

  public static List<String> requireAcl(List<String> acl) {
    if (acl == null || acl.isEmpty() || acl.size() > 8) {
      throw new VectorException(VectorException.Kind.INVALID_REQUEST, "ACL must contain 1 to 8 principals");
    }
    for (String principal : acl) {
      ActorId.parse(principal);
    }
    return List.copyOf(acl);
  }

  public static String requireText(String text, int max) {
    if (text == null || text.isBlank() || text.length() > max) {
      throw new VectorException(VectorException.Kind.INVALID_REQUEST, "Text is missing or too long");
    }
    return text;
  }

  public static String requireSourceId(String sourceId) {
    if (sourceId == null || !sourceId.matches("^[a-z0-9][a-z0-9-]{0,63}$")) {
      throw new VectorException(VectorException.Kind.INVALID_REQUEST, "sourceId is invalid");
    }
    return sourceId;
  }
}
