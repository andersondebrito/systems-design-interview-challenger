package io.github.systemsdesignchallenger.mcp.domain;

public final class AgentBounds {
  private AgentBounds() {}

  public static String requirePrompt(String prompt, int maxChars) {
    if (prompt == null || prompt.isBlank() || prompt.length() > maxChars) {
      throw new McpException(McpException.Kind.INVALID_REQUEST, "Prompt is missing or too long");
    }
    return prompt;
  }

  public static void requireBudget(int used, int maxToolCalls) {
    if (used >= maxToolCalls) {
      throw new McpException(McpException.Kind.FORBIDDEN, "Tool budget exceeded");
    }
  }

  public static String requireTicketId(String ticketId) {
    if (ticketId == null || !ticketId.matches("^[a-z0-9][a-z0-9-]{0,31}$")) {
      throw new McpException(McpException.Kind.INVALID_REQUEST, "Ticket id is invalid");
    }
    return ticketId;
  }
}
