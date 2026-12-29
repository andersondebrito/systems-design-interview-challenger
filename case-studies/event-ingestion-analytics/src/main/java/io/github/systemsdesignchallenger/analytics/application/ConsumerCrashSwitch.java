package io.github.systemsdesignchallenger.analytics.application;

import java.util.concurrent.atomic.AtomicBoolean;

public final class ConsumerCrashSwitch {
  private final AtomicBoolean failBeforeCommit = new AtomicBoolean(false);
  private final AtomicBoolean failAfterCommit = new AtomicBoolean(false);

  public void failNextBeforeCommit() {
    failBeforeCommit.set(true);
  }

  public void failNextAfterCommit() {
    failAfterCommit.set(true);
  }

  public boolean consumeBeforeCommit() {
    return failBeforeCommit.compareAndSet(true, false);
  }

  public boolean consumeAfterCommit() {
    return failAfterCommit.compareAndSet(true, false);
  }
}
