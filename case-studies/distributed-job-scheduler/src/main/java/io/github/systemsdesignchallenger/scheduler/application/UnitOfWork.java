package io.github.systemsdesignchallenger.scheduler.application;

import java.util.function.Supplier;

public interface UnitOfWork {
  <T> T call(Supplier<T> work);
}
