package io.github.systemsdesignchallenger.mcp.domain;

import java.time.Instant;

public final class ApprovalPolicy {
  private ApprovalPolicy() {}

  public static void requireMatch(
      String expectedTool,
      String expectedHash,
      String expectedPrincipal,
      String actualTool,
      String actualHash,
      String actualPrincipal,
      Instant expiresAt,
      Instant usedAt,
      Instant now) {
    if (expiresAt == null || now == null || !now.isBefore(expiresAt)) {
      throw new McpException(McpException.Kind.FORBIDDEN, "Approval is missing or expired");
    }
    if (usedAt != null) {
      throw new McpException(McpException.Kind.CONFLICT, "Approval was already used");
    }
    if (!expectedTool.equals(actualTool)
        || !expectedHash.equals(actualHash)
        || !expectedPrincipal.equals(actualPrincipal)) {
      throw new McpException(McpException.Kind.FORBIDDEN, "Approval does not match the exact action");
    }
  }

  public static boolean canApprove(String role) {
    return "ADMIN".equals(role) || "OWNER".equals(role);
  }

  public static boolean canRead(String actor, java.util.List<String> acl) {
    return acl != null && acl.contains(actor);
  }
}
