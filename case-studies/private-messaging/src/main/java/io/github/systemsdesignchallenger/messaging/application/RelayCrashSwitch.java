package io.github.systemsdesignchallenger.messaging.application;

import java.util.concurrent.atomic.AtomicBoolean;

public final class RelayCrashSwitch {
  private final AtomicBoolean armed = new AtomicBoolean(false);

  public void arm() {
    armed.set(true);
  }

  public boolean consume() {
    return armed.compareAndSet(true, false);
  }
}
