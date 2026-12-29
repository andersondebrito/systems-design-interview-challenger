package io.github.systemsdesignchallenger.mcp.domain;

import java.util.Set;

public final class ToolNames {
  public static final String LIST = "list_synthetic_tickets";
  public static final String PROPOSE = "propose_ticket_status_change";
  public static final String APPLY = "apply_ticket_status_change";
  public static final Set<String> ALLOWLIST = Set.of(LIST, PROPOSE, APPLY);

  private ToolNames() {}

  public static String requireAllowed(String toolName) {
    if (toolName == null || !ALLOWLIST.contains(toolName)) {
      throw new McpException(McpException.Kind.FORBIDDEN, "Unknown or disallowed tool");
    }
    return toolName;
  }

  public static boolean mutates(String toolName) {
    return APPLY.equals(toolName);
  }
}
