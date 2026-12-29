package io.github.systemsdesignchallenger.rag.application;

import io.github.systemsdesignchallenger.rag.domain.PromptAssembly.AssembledPrompt;
import io.github.systemsdesignchallenger.rag.domain.PromptAssembly.DataChunk;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ExtractiveStubAnswerProvider implements AnswerProvider {
  private static final Pattern FACT = Pattern.compile("(?i)\\b([a-z][a-z0-9-]{1,31}) code is ([A-Z0-9-]{2,32})\\b");
  private static final Set<String> STOP = Set.of(
      "what", "is", "the", "a", "an", "of", "for", "to", "and", "or", "please", "tell", "me");

  @Override
  public AnswerDraft generate(AssembledPrompt prompt, Duration timeout, int maxAnswerChars) {
    if (timeout == null || timeout.isZero() || timeout.isNegative()) {
      return abstain("timeout");
    }
    if (prompt.data().isEmpty()) {
      return abstain("no-evidence");
    }
    Map<String, Set<String>> facts = new LinkedHashMap<>();
    Map<String, List<UUID>> factChunks = new LinkedHashMap<>();
    for (DataChunk chunk : prompt.data()) {
      Matcher matcher = FACT.matcher(chunk.text());
      while (matcher.find()) {
        String key = matcher.group(1).toLowerCase(Locale.ROOT);
        String value = matcher.group(2);
        facts.computeIfAbsent(key, ignored -> new LinkedHashSet<>()).add(value);
        factChunks.computeIfAbsent(key + "=" + value, ignored -> new ArrayList<>())
            .add(UUID.fromString(chunk.chunkId()));
      }
    }
    List<String> queryTokens = tokens(prompt.user());
    String matchedKey = null;
    for (String key : facts.keySet()) {
      if (queryTokens.contains(key) || prompt.user().toLowerCase(Locale.ROOT).contains(key)) {
        matchedKey = key;
        break;
      }
    }
    if (matchedKey == null) {
      return abstain("no-evidence");
    }
    Set<String> values = facts.get(matchedKey);
    if (values.size() != 1) {
      return abstain("conflict");
    }
    String value = values.iterator().next();
    String answer = matchedKey + " code is " + value;
    if (answer.length() > maxAnswerChars) {
      return abstain("budget");
    }
    return new AnswerDraft(answer, List.copyOf(factChunks.get(matchedKey + "=" + value)), false, "grounded");
  }

  @Override
  public String name() {
    return "extractive-stub";
  }

  private static AnswerDraft abstain(String reason) {
    return new AnswerDraft("", List.of(), true, reason);
  }

  private static List<String> tokens(String text) {
    List<String> tokens = new ArrayList<>();
    for (String token : text.toLowerCase(Locale.ROOT).split("[^a-z0-9-]+")) {
      if (!token.isBlank() && !STOP.contains(token)) {
        tokens.add(token);
      }
    }
    return tokens;
  }
}
