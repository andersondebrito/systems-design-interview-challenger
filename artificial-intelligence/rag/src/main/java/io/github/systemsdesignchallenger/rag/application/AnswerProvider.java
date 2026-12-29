package io.github.systemsdesignchallenger.rag.application;

import io.github.systemsdesignchallenger.rag.domain.PromptAssembly.AssembledPrompt;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

public interface AnswerProvider {
  AnswerDraft generate(AssembledPrompt prompt, Duration timeout, int maxAnswerChars);

  String name();

  record AnswerDraft(String answer, List<UUID> citationIds, boolean abstained, String reason) {}
}
