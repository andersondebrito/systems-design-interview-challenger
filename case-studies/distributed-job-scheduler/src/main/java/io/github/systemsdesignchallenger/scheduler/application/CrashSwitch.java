package io.github.systemsdesignchallenger.scheduler.application;

import java.util.concurrent.atomic.AtomicBoolean;

public final class CrashSwitch {
  private final AtomicBoolean armed = new AtomicBoolean(false);

  public void arm() {
    armed.set(true);
  }

  public void disarm() {
    armed.set(false);
  }

  public void tripIfArmed() {
    if (armed.compareAndSet(true, false)) {
      throw new IllegalStateException("Simulated interruption after the effect");
    }
  }
}
