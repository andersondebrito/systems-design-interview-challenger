package io.github.systemsdesignchallenger.checkout.application;

import java.util.concurrent.atomic.AtomicBoolean;

public final class RollbackSwitch {
  private final AtomicBoolean failBeforeCommit = new AtomicBoolean(false);

  public void failNextCreate() {
    failBeforeCommit.set(true);
  }

  public boolean consume() {
    return failBeforeCommit.compareAndSet(true, false);
  }
}
