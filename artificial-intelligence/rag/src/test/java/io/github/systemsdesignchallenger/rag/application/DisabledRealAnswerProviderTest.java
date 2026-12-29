package io.github.systemsdesignchallenger.rag.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.systemsdesignchallenger.rag.domain.PromptAssembly;
import io.github.systemsdesignchallenger.rag.domain.RagException;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

class DisabledRealAnswerProviderTest {
  @Test
  void realProviderStaysOffWithoutConsentAndIsNotALiveLlm() {
    DisabledRealAnswerProvider disabled = new DisabledRealAnswerProvider(false, false);
    RagException off = assertThrows(
        RagException.class,
        () -> disabled.generate(PromptAssembly.assemble("east", List.of()), Duration.ofMillis(10), 40));
    assertEquals(RagException.Kind.UNAVAILABLE, off.kind());
    DisabledRealAnswerProvider noConsent = new DisabledRealAnswerProvider(true, false);
    RagException consent = assertThrows(
        RagException.class,
        () -> noConsent.generate(PromptAssembly.assemble("east", List.of()), Duration.ofMillis(10), 40));
    assertEquals(RagException.Kind.FORBIDDEN, consent.kind());
    DisabledRealAnswerProvider consented = new DisabledRealAnswerProvider(true, true);
    RagException missing = assertThrows(
        RagException.class,
        () -> consented.generate(PromptAssembly.assemble("east", List.of()), Duration.ofMillis(10), 40));
    assertEquals(RagException.Kind.UNAVAILABLE, missing.kind());
    assertEquals("real-disabled", disabled.name());
  }
}
