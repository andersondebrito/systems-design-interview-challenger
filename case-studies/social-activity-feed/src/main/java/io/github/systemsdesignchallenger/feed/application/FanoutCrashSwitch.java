package io.github.systemsdesignchallenger.feed.application;

import java.util.concurrent.atomic.AtomicBoolean;

public final class FanoutCrashSwitch {
  private final AtomicBoolean armed = new AtomicBoolean(false);

  public void arm() {
    armed.set(true);
  }

  public void disarm() {
    armed.set(false);
  }

  public void tripIfArmed() {
    if (armed.compareAndSet(true, false)) {
      throw new IllegalStateException("Injected fan-out failure after one batch");
    }
  }
}
