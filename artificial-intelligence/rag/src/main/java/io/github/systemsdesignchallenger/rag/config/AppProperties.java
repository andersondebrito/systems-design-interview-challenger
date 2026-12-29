package io.github.systemsdesignchallenger.rag.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public record AppProperties(
    Embedding embedding, Retrieval retrieval, Chunking chunking, Provider provider, List<Client> clients) {
  public AppProperties {
    if (embedding == null
        || blank(embedding.model())
        || blank(embedding.version())
        || embedding.dimension() != 8) {
      throw new IllegalStateException("Embedding fixture settings are required");
    }
    if (retrieval == null || retrieval.maxTopK() < 1 || retrieval.maxQueryChars() < 16) {
      throw new IllegalStateException("Retrieval bounds are invalid");
    }
    if (chunking == null || chunking.maxChars() < 32 || chunking.maxChunks() < 1 || chunking.charsPerToken() < 1) {
      throw new IllegalStateException("Chunking settings are invalid");
    }
    if (provider == null
        || blank(provider.mode())
        || provider.timeoutMs() < 1
        || provider.maxAnswerChars() < 16
        || provider.maxContextChars() < 16
        || provider.real() == null) {
      throw new IllegalStateException("Provider settings are invalid");
    }
    if (clients == null || clients.isEmpty()) {
      throw new IllegalStateException("Synthetic clients are required");
    }
    for (Client client : clients) {
      if (blank(client.username())
          || blank(client.password())
          || blank(client.role())
          || blank(client.tenant())) {
        throw new IllegalStateException("Each synthetic client needs a username, role, tenant, and a non-blank password");
      }
    }
  }

  private static boolean blank(String value) {
    return value == null || value.isBlank();
  }

  public record Embedding(String model, String version, int dimension) {}

  public record Retrieval(int maxTopK, int maxQueryChars) {}

  public record Chunking(int maxChars, int maxChunks, int charsPerToken) {}

  public record Provider(String mode, int timeoutMs, int maxAnswerChars, int maxContextChars, Real real) {}

  public record Real(boolean enabled, boolean consent) {}

  public record Client(String username, String password, String role, String tenant) {}
}
