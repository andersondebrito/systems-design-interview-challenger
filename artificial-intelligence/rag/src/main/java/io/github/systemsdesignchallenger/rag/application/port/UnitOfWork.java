package io.github.systemsdesignchallenger.rag.application.port;

import java.util.function.Supplier;

public interface UnitOfWork {
  <T> T call(Supplier<T> work);
}
