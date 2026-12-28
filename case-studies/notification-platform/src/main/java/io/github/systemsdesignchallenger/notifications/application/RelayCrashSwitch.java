package io.github.systemsdesignchallenger.notifications.application;

import java.util.concurrent.atomic.AtomicBoolean;

public final class RelayCrashSwitch {
  private final AtomicBoolean failNext = new AtomicBoolean();

  public void failNextPublish() {
    failNext.set(true);
  }

  public boolean consume() {
    return failNext.compareAndSet(true, false);
  }
}
