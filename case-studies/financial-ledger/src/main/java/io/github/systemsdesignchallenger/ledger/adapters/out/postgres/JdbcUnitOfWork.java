package io.github.systemsdesignchallenger.ledger.adapters.out.postgres;

import io.github.systemsdesignchallenger.ledger.application.port.UnitOfWork;
import java.util.function.Supplier;
import org.springframework.transaction.support.TransactionTemplate;

public final class JdbcUnitOfWork implements UnitOfWork {
  private final TransactionTemplate transactions;

  public JdbcUnitOfWork(TransactionTemplate transactions) {
    this.transactions = transactions;
  }

  @Override
  public <T> T call(Supplier<T> work) {
    return transactions.execute(status -> work.get());
  }
}
