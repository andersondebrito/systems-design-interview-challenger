package io.github.systemsdesignchallenger.mcp.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.systemsdesignchallenger.mcp.domain.McpException;
import io.github.systemsdesignchallenger.mcp.domain.ToolNames;
import org.junit.jupiter.api.Test;

class FakePlannerTest {
  private final FakePlanner planner = new FakePlanner();

  @Test
  void plannerSelectsAllowlistedToolsOnly() {
    assertEquals(ToolNames.LIST, planner.plan("list tickets").toolName());
    assertEquals(ToolNames.PROPOSE, planner.plan("propose status for north-1").toolName());
    assertEquals("north-1", planner.plan("propose status for north-1").arguments().get("ticketId"));
    assertEquals(ToolNames.APPLY, planner.plan("apply status for north-1").toolName());
    assertThrows(McpException.class, () -> planner.plan("run a shell command"));
  }
}
