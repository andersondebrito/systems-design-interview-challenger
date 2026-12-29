package io.github.systemsdesignchallenger.mcp.adapters.in.mcp;

import io.github.systemsdesignchallenger.mcp.application.TicketTools;
import io.github.systemsdesignchallenger.mcp.application.port.TicketStore.ActionRecord;
import io.github.systemsdesignchallenger.mcp.application.port.TicketStore.TicketRecord;
import io.github.systemsdesignchallenger.mcp.domain.ActorId;
import io.github.systemsdesignchallenger.mcp.domain.McpException;
import io.github.systemsdesignchallenger.mcp.domain.TenantId;
import io.github.systemsdesignchallenger.mcp.domain.ToolNames;
import io.modelcontextprotocol.json.McpJsonDefaults;
import io.modelcontextprotocol.server.McpServer;
import io.modelcontextprotocol.server.McpSyncServer;
import io.modelcontextprotocol.server.transport.StdioServerTransportProvider;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.ServerCapabilities;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import io.modelcontextprotocol.spec.McpSchema.Tool;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class TicketMcpServer {
  private final TicketTools tools;
  private final TenantId tenantId;
  private final ActorId principal;
  private final String role;

  public TicketMcpServer(TicketTools tools, TenantId tenantId, ActorId principal, String role) {
    this.tools = tools;
    this.tenantId = tenantId;
    this.principal = principal;
    this.role = role;
  }

  public McpSyncServer start() {
    StdioServerTransportProvider transport = new StdioServerTransportProvider(McpJsonDefaults.getMapper());
    return McpServer.sync(transport)
        .serverInfo("synthetic-ticket-mcp", "1.0.0")
        .capabilities(ServerCapabilities.builder().tools(true).build())
        .toolCall(listTool(), (exchange, request) -> text(safe(() -> tools.list(tenantId, principal.value()))))
        .toolCall(proposeTool(), (exchange, request) -> text(safe(() -> propose(request.arguments()))))
        .toolCall(applyTool(), (exchange, request) -> text(safe(() -> apply(request.arguments()))))
        .build();
  }

  private String propose(Map<String, Object> arguments) {
    ActionRecord action = tools.propose(
        tenantId,
        principal.value(),
        stringArg(arguments, "ticketId"),
        stringArg(arguments, "status"),
        longArg(arguments, "expectedVersion"));
    return "actionId=" + action.id() + " argsHash=" + action.argsHash() + " ticketId=" + action.ticketId();
  }

  private String apply(Map<String, Object> arguments) {
    if ("READER".equals(role)) {
      throw new McpException(McpException.Kind.FORBIDDEN, "Apply is not allowed");
    }
    TicketRecord ticket = tools.apply(
        tenantId,
        principal.value(),
        UUID.fromString(stringArg(arguments, "actionId")),
        stringArg(arguments, "ticketId"),
        stringArg(arguments, "status"),
        longArg(arguments, "expectedVersion"));
    return ticket.id() + " " + ticket.status() + " v" + ticket.version();
  }

  private static Tool listTool() {
    return Tool.builder(ToolNames.LIST, McpJsonDefaults.getMapper(), "{\"type\":\"object\",\"additionalProperties\":false}")
        .description("List synthetic tickets authorized for the bound principal")
        .build();
  }

  private static Tool proposeTool() {
    return Tool.builder(ToolNames.PROPOSE, McpJsonDefaults.getMapper(), schemaJson(false))
        .description("Propose a ticket status change without mutating state")
        .build();
  }

  private static Tool applyTool() {
    return Tool.builder(ToolNames.APPLY, McpJsonDefaults.getMapper(), schemaJson(true))
        .description("Apply a previously approved ticket status change")
        .build();
  }

  private static String schemaJson(boolean requireAction) {
    if (requireAction) {
      return """
          {"type":"object","properties":{"ticketId":{"type":"string"},"status":{"type":"string"},"expectedVersion":{"type":"integer"},"actionId":{"type":"string"}},"required":["ticketId","status","expectedVersion","actionId"]}
          """;
    }
    return """
        {"type":"object","properties":{"ticketId":{"type":"string"},"status":{"type":"string"},"expectedVersion":{"type":"integer"}},"required":["ticketId","status","expectedVersion"]}
        """;
  }

  private static CallToolResult text(ToolOutcome outcome) {
    return CallToolResult.builder()
        .content(List.of(TextContent.builder(outcome.body()).build()))
        .isError(outcome.error())
        .build();
  }

  private static ToolOutcome safe(ToolCall call) {
    try {
      return new ToolOutcome(call.run(), false);
    } catch (McpException ex) {
      return new ToolOutcome(ex.getMessage(), true);
    } catch (RuntimeException ex) {
      return new ToolOutcome("Tool call failed closed", true);
    }
  }

  private static String stringArg(Map<String, Object> arguments, String name) {
    Object value = arguments == null ? null : arguments.get(name);
    if (value == null) {
      throw new McpException(McpException.Kind.INVALID_REQUEST, "Tool arguments are invalid");
    }
    return String.valueOf(value);
  }

  private static long longArg(Map<String, Object> arguments, String name) {
    Object value = arguments == null ? null : arguments.get(name);
    if (value instanceof Number number) {
      return number.longValue();
    }
    if (value != null) {
      return Long.parseLong(String.valueOf(value));
    }
    throw new McpException(McpException.Kind.INVALID_REQUEST, "Tool arguments are invalid");
  }

  @FunctionalInterface
  private interface ToolCall {
    String run();
  }

  private record ToolOutcome(String body, boolean error) {}
}
