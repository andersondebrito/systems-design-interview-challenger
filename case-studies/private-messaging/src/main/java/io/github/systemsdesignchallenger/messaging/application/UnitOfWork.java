package io.github.systemsdesignchallenger.messaging.application;

import java.util.function.Supplier;

public interface UnitOfWork {
  <T> T call(Supplier<T> work);
}
