package io.github.systemsdesignchallenger.rag.domain;

import java.util.List;

public final class RagBounds {
  private RagBounds() {}

  public static int requireTopK(Integer topK, int maxTopK) {
    if (topK == null || topK < 1 || topK > maxTopK) {
      throw new RagException(RagException.Kind.INVALID_REQUEST, "topK is out of bounds");
    }
    return topK;
  }

  public static String requireQuery(String query, int maxChars) {
    if (query == null || query.isBlank() || query.length() > maxChars) {
      throw new RagException(RagException.Kind.INVALID_REQUEST, "Query is missing or too long");
    }
    return query;
  }

  public static String requireText(String text, int max) {
    if (text == null || text.isBlank() || text.length() > max) {
      throw new RagException(RagException.Kind.INVALID_REQUEST, "Text is missing or too long");
    }
    return text;
  }

  public static String requireSourceId(String sourceId) {
    if (sourceId == null || !sourceId.matches("^[a-z0-9][a-z0-9-]{0,63}$")) {
      throw new RagException(RagException.Kind.INVALID_REQUEST, "sourceId is invalid");
    }
    return sourceId;
  }

  public static List<String> requireAcl(List<String> acl) {
    if (acl == null || acl.isEmpty() || acl.size() > 8) {
      throw new RagException(RagException.Kind.INVALID_REQUEST, "ACL must contain 1 to 8 principals");
    }
    for (String principal : acl) {
      ActorId.parse(principal);
    }
    return List.copyOf(acl);
  }
}
