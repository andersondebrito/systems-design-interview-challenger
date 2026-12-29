package io.github.systemsdesignchallenger.rag.application;

import io.github.systemsdesignchallenger.rag.domain.PromptAssembly.AssembledPrompt;
import io.github.systemsdesignchallenger.rag.domain.RagException;
import java.time.Duration;

public final class DisabledRealAnswerProvider implements AnswerProvider {
  private final boolean enabled;
  private final boolean consent;

  public DisabledRealAnswerProvider(boolean enabled, boolean consent) {
    this.enabled = enabled;
    this.consent = consent;
  }

  @Override
  public AnswerDraft generate(AssembledPrompt prompt, Duration timeout, int maxAnswerChars) {
    if (!enabled) {
      throw new RagException(RagException.Kind.UNAVAILABLE, "Real answer provider is disabled");
    }
    if (!consent) {
      throw new RagException(RagException.Kind.FORBIDDEN, "Real answer provider requires operator consent");
    }
    throw new RagException(
        RagException.Kind.UNAVAILABLE, "Real answer provider is not configured in this local study module");
  }

  @Override
  public String name() {
    return "real-disabled";
  }
}
