package io.github.systemsdesignchallenger.video.application;

import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.stereotype.Component;

@Component
public final class TranscodeSwitch {
  private final AtomicBoolean failNext = new AtomicBoolean(false);

  public void failNext() {
    failNext.set(true);
  }

  public boolean consumeFailure() {
    return failNext.compareAndSet(true, false);
  }
}
