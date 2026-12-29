package io.github.systemsdesignchallenger.dispatch.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.systemsdesignchallenger.dispatch.domain.DispatchException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class SearchBulkheadTest {
  @Test
  void saturatedSearchIsRejected() throws Exception {
    SearchBulkhead bulkhead = new SearchBulkhead(1);
    CountDownLatch entered = new CountDownLatch(1);
    CountDownLatch release = new CountDownLatch(1);
    Thread holder = new Thread(() -> bulkhead.call(() -> {
      entered.countDown();
      try {
        if (!release.await(2, TimeUnit.SECONDS)) {
          throw new IllegalStateException("release timed out");
        }
      } catch (InterruptedException ex) {
        Thread.currentThread().interrupt();
        throw new IllegalStateException(ex);
      }
      return "held";
    }));
    holder.start();
    if (!entered.await(2, TimeUnit.SECONDS)) {
      throw new AssertionError("bulkhead holder did not start");
    }
    DispatchException ex = assertThrows(DispatchException.class, () -> bulkhead.call(() -> "blocked"));
    assertEquals(DispatchException.Kind.UNAVAILABLE, ex.kind());
    release.countDown();
    holder.join(2000);
    assertEquals("after", bulkhead.call(() -> "after"));
  }
}
