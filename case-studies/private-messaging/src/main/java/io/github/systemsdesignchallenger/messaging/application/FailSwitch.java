package io.github.systemsdesignchallenger.messaging.application;

import java.util.concurrent.atomic.AtomicBoolean;

public final class FailSwitch {
  private final AtomicBoolean armed = new AtomicBoolean(false);

  public void arm() {
    armed.set(true);
  }

  public void disarm() {
    armed.set(false);
  }

  public void tripIfArmed() {
    if (armed.compareAndSet(true, false)) {
      throw new IllegalStateException("Injected failure after sequence allocation");
    }
  }
}
