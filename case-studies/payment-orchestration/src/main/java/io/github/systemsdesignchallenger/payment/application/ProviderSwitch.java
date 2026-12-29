package io.github.systemsdesignchallenger.payment.application;

import java.util.concurrent.atomic.AtomicReference;

public final class ProviderSwitch {
  public enum Mode {
    SUCCESS,
    DECLINE,
    TIMEOUT_AFTER_ACCEPT
  }

  private final AtomicReference<Mode> mode = new AtomicReference<>(Mode.SUCCESS);

  public void next(Mode next) {
    mode.set(next);
  }

  public Mode consume() {
    return mode.getAndSet(Mode.SUCCESS);
  }
}
