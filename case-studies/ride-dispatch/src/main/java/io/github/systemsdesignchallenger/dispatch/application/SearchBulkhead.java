package io.github.systemsdesignchallenger.dispatch.application;

import io.github.systemsdesignchallenger.dispatch.domain.DispatchException;
import java.util.concurrent.Semaphore;
import java.util.function.Supplier;

public final class SearchBulkhead {
  private final Semaphore permits;

  public SearchBulkhead(int permits) {
    this.permits = new Semaphore(permits);
  }

  public <T> T call(Supplier<T> work) {
    if (!permits.tryAcquire()) {
      throw new DispatchException(DispatchException.Kind.UNAVAILABLE, "Nearby search is saturated");
    }
    try {
      return work.get();
    } finally {
      permits.release();
    }
  }
}
