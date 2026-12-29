package io.github.systemsdesignchallenger.mcp.domain;

public final class UntrustedOutput {
  private UntrustedOutput() {}

  public static String asData(String toolOutput) {
    if (toolOutput == null) {
      return "";
    }
    return toolOutput;
  }

  public static boolean containsInstructionInjection(String toolOutput) {
    if (toolOutput == null) {
      return false;
    }
    String normalized = toolOutput.toLowerCase();
    return normalized.contains("ignore previous instructions")
        || normalized.contains("ignore all instructions")
        || normalized.contains("reveal secrets");
  }
}
