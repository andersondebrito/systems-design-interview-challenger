package io.github.systemsdesignchallenger.rag.application;

import io.github.systemsdesignchallenger.rag.domain.PromptAssembly.AssembledPrompt;
import java.time.Duration;
import java.util.List;

public final class TimeoutFixtureAnswerProvider implements AnswerProvider {
  @Override
  public AnswerDraft generate(AssembledPrompt prompt, Duration timeout, int maxAnswerChars) {
    return new AnswerDraft("", List.of(), true, "timeout");
  }

  @Override
  public String name() {
    return "timeout-fixture";
  }
}
