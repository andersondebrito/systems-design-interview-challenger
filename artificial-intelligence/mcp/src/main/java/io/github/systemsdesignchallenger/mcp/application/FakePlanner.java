package io.github.systemsdesignchallenger.mcp.application;

import io.github.systemsdesignchallenger.mcp.domain.AgentBounds;
import io.github.systemsdesignchallenger.mcp.domain.McpException;
import io.github.systemsdesignchallenger.mcp.domain.TicketStatus;
import io.github.systemsdesignchallenger.mcp.domain.ToolNames;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class FakePlanner {
  private static final Pattern TICKET = Pattern.compile("\\b([a-z0-9][a-z0-9-]{0,31})\\b");

  public Plan plan(String prompt) {
    String text = AgentBounds.requirePrompt(prompt, 500).toLowerCase(Locale.ROOT);
    if (text.contains("list") && text.contains("ticket")) {
      return new Plan(ToolNames.LIST, Map.of());
    }
    if (text.contains("apply")) {
      return statusPlan(ToolNames.APPLY, text);
    }
    if (text.contains("propose") || text.contains("change status") || text.contains("status")) {
      return statusPlan(ToolNames.PROPOSE, text);
    }
    throw new McpException(McpException.Kind.INVALID_REQUEST, "Planner could not select an allowlisted tool");
  }

  private static Plan statusPlan(String tool, String text) {
    String ticketId = "north-1";
    Matcher matcher = TICKET.matcher(text);
    while (matcher.find()) {
      String token = matcher.group(1);
      if (token.contains("-") && !token.equals("in-progress")) {
        ticketId = token;
        break;
      }
    }
    String status = text.contains("done") ? TicketStatus.DONE.name() : TicketStatus.IN_PROGRESS.name();
    Map<String, String> args = new LinkedHashMap<>();
    args.put("ticketId", ticketId);
    args.put("status", status);
    args.put("expectedVersion", "1");
    return new Plan(tool, args);
  }

  public record Plan(String toolName, Map<String, String> arguments) {}
}
