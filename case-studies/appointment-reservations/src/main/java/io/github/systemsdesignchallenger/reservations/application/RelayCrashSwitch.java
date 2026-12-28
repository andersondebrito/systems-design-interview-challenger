package io.github.systemsdesignchallenger.reservations.application;

import java.util.concurrent.atomic.AtomicBoolean;

public final class RelayCrashSwitch {
  private final AtomicBoolean failAfterPublish = new AtomicBoolean(false);

  public void failNextPublish() {
    failAfterPublish.set(true);
  }

  public boolean consume() {
    return failAfterPublish.compareAndSet(true, false);
  }
}
