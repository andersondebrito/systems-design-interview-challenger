package io.github.systemsdesignchallenger.mcp.domain;

public enum TicketStatus {
  OPEN,
  IN_PROGRESS,
  DONE;

  public static TicketStatus parse(String value) {
    if (value == null) {
      throw new McpException(McpException.Kind.INVALID_REQUEST, "Ticket status is required");
    }
    try {
      return TicketStatus.valueOf(value);
    } catch (IllegalArgumentException ex) {
      throw new McpException(McpException.Kind.INVALID_REQUEST, "Ticket status is invalid");
    }
  }

  public boolean canMoveTo(TicketStatus next) {
    return (this == OPEN && next == IN_PROGRESS)
        || (this == IN_PROGRESS && next == DONE)
        || (this == OPEN && next == DONE);
  }
}
