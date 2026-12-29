package io.github.systemsdesignchallenger.payment.application;

import java.util.concurrent.atomic.AtomicBoolean;

public final class RollbackSwitch {
  private final AtomicBoolean failBeforeCommit = new AtomicBoolean(false);

  public void failNextWrite() {
    failBeforeCommit.set(true);
  }

  public boolean consume() {
    return failBeforeCommit.compareAndSet(true, false);
  }
}
