package io.github.systemsdesignchallenger.vectors.application.port;

import java.util.function.Supplier;

public interface UnitOfWork {
  <T> T call(Supplier<T> work);
}
