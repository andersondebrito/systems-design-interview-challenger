package io.github.systemsdesignchallenger.vectors.domain;

import java.util.List;

public final class AccessRules {
  private AccessRules() {}

  public static boolean canWrite(String role) {
    return "ADMIN".equals(role) || "OWNER".equals(role);
  }

  public static boolean canDelete(String role, String actor, String ownerId) {
    return "ADMIN".equals(role) || ("OWNER".equals(role) && actor.equals(ownerId));
  }

  public static boolean canRead(String actor, List<String> acl, boolean deleted) {
    return !deleted && acl != null && acl.contains(actor);
  }

  public static void requireWrite(String role) {
    if (!canWrite(role)) {
      throw new VectorException(VectorException.Kind.FORBIDDEN, "Write is not allowed");
    }
  }
}
