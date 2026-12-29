package io.github.systemsdesignchallenger.mcp.domain;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeMap;

public final class ArgumentNormalizer {
  private ArgumentNormalizer() {}

  public static String canonicalJson(Map<String, ?> arguments) {
    if (arguments == null) {
      throw new McpException(McpException.Kind.INVALID_REQUEST, "Tool arguments are required");
    }
    TreeMap<String, String> sorted = new TreeMap<>();
    for (Map.Entry<String, ?> entry : arguments.entrySet()) {
      if (entry.getKey() == null || entry.getKey().isBlank() || entry.getValue() == null) {
        throw new McpException(McpException.Kind.INVALID_REQUEST, "Tool arguments are invalid");
      }
      sorted.put(entry.getKey(), String.valueOf(entry.getValue()));
    }
    StringBuilder builder = new StringBuilder("{");
    boolean first = true;
    for (Map.Entry<String, String> entry : sorted.entrySet()) {
      if (!first) {
        builder.append(',');
      }
      first = false;
      builder.append('"').append(escape(entry.getKey())).append("\":\"").append(escape(entry.getValue())).append('"');
    }
    return builder.append('}').toString();
  }

  public static String sha256(String canonicalJson) {
    try {
      byte[] digest = MessageDigest.getInstance("SHA-256").digest(canonicalJson.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(digest);
    } catch (NoSuchAlgorithmException ex) {
      throw new McpException(McpException.Kind.UNAVAILABLE, "SHA-256 is unavailable");
    }
  }

  public static String hash(Map<String, ?> arguments) {
    return sha256(canonicalJson(arguments));
  }

  private static String escape(String value) {
    return value.replace("\\", "\\\\").replace("\"", "\\\"");
  }
}
