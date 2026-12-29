package io.github.systemsdesignchallenger.checkout.application;

import java.util.concurrent.atomic.AtomicReference;

public final class PaymentSwitch {
  public enum Mode {
    SUCCESS,
    DECLINE,
    TIMEOUT_AFTER_ACCEPT
  }

  private final AtomicReference<Mode> next = new AtomicReference<>(Mode.SUCCESS);

  public void next(Mode mode) {
    next.set(mode);
  }

  public Mode consume() {
    return next.getAndSet(Mode.SUCCESS);
  }
}
