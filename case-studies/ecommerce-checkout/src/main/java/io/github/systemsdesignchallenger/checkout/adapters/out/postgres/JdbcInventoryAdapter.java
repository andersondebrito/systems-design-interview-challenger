package io.github.systemsdesignchallenger.checkout.adapters.out.postgres;

import io.github.systemsdesignchallenger.checkout.application.CheckoutLine;
import io.github.systemsdesignchallenger.checkout.application.InventoryPort;
import io.github.systemsdesignchallenger.checkout.application.UnitOfWork;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

public final class JdbcInventoryAdapter implements InventoryPort {
  private final JdbcClient jdbc;
  private final UnitOfWork unitOfWork;
  private final Clock clock;

  public JdbcInventoryAdapter(JdbcClient jdbc, UnitOfWork unitOfWork, Clock clock) {
    this.jdbc = jdbc;
    this.unitOfWork = unitOfWork;
    this.clock = clock;
  }

  @Override
  public ReserveResult reserve(UUID reservationId, UUID checkoutId, List<CheckoutLine> lines) {
    return unitOfWork.call(() -> {
      Optional<String> existing = jdbc.sql("""
              SELECT status FROM inventory.reservations WHERE reservation_id = :id FOR UPDATE
              """)
          .param("id", reservationId)
          .query(String.class)
          .optional();
      if (existing.isPresent()) {
        return "RESERVED".equals(existing.get()) ? ReserveResult.ALREADY_RESERVED : ReserveResult.INSUFFICIENT;
      }
      for (CheckoutLine line : lines) {
        jdbc.sql("""
                SELECT available FROM inventory.items WHERE sku = :sku FOR UPDATE
                """)
            .param("sku", line.sku().value())
            .query(Integer.class)
            .optional();
      }
      Optional<String> raced = jdbc.sql("""
              SELECT status FROM inventory.reservations WHERE reservation_id = :id FOR UPDATE
              """)
          .param("id", reservationId)
          .query(String.class)
          .optional();
      if (raced.isPresent()) {
        return "RESERVED".equals(raced.get()) ? ReserveResult.ALREADY_RESERVED : ReserveResult.INSUFFICIENT;
      }
      for (CheckoutLine line : lines) {
        Integer available = jdbc.sql("""
                SELECT available FROM inventory.items WHERE sku = :sku
                """)
            .param("sku", line.sku().value())
            .query(Integer.class)
            .optional()
            .orElse(0);
        if (available < line.quantity().value()) {
          return ReserveResult.INSUFFICIENT;
        }
      }
      Timestamp now = Timestamp.from(clock.instant());
      int inserted = jdbc.sql("""
              INSERT INTO inventory.reservations (reservation_id, checkout_id, status, created_at, updated_at)
              VALUES (:id, :checkoutId, 'RESERVED', :now, :now)
              ON CONFLICT (reservation_id) DO NOTHING
              """)
          .param("id", reservationId)
          .param("checkoutId", checkoutId)
          .param("now", now)
          .update();
      if (inserted == 0) {
        Optional<String> stored = jdbc.sql("""
                SELECT status FROM inventory.reservations WHERE reservation_id = :id FOR UPDATE
                """)
            .param("id", reservationId)
            .query(String.class)
            .optional();
        return stored.filter("RESERVED"::equals).isPresent()
            ? ReserveResult.ALREADY_RESERVED
            : ReserveResult.INSUFFICIENT;
      }
      for (CheckoutLine line : lines) {
        jdbc.sql("""
                UPDATE inventory.items
                SET available = available - :qty, reserved = reserved + :qty
                WHERE sku = :sku
                """)
            .param("qty", line.quantity().value())
            .param("sku", line.sku().value())
            .update();
        jdbc.sql("""
                INSERT INTO inventory.reservation_lines (reservation_id, sku, quantity)
                VALUES (:id, :sku, :qty)
                """)
            .param("id", reservationId)
            .param("sku", line.sku().value())
            .param("qty", line.quantity().value())
            .update();
      }
      return ReserveResult.RESERVED;
    });
  }

  @Override
  public void release(UUID reservationId) {
    unitOfWork.call(() -> {
      Optional<String> status = jdbc.sql("""
              SELECT status FROM inventory.reservations WHERE reservation_id = :id FOR UPDATE
              """)
          .param("id", reservationId)
          .query(String.class)
          .optional();
      if (status.isEmpty() || "RELEASED".equals(status.get())) {
        return null;
      }
      List<CheckoutLineQty> lines = jdbc.sql("""
              SELECT sku, quantity FROM inventory.reservation_lines WHERE reservation_id = :id
              """)
          .param("id", reservationId)
          .query((rs, row) -> new CheckoutLineQty(rs.getString("sku"), rs.getInt("quantity")))
          .list();
      for (CheckoutLineQty line : lines) {
        jdbc.sql("""
                UPDATE inventory.items
                SET available = available + :qty, reserved = reserved - :qty
                WHERE sku = :sku
                """)
            .param("qty", line.quantity())
            .param("sku", line.sku())
            .update();
      }
      jdbc.sql("""
              UPDATE inventory.reservations
              SET status = 'RELEASED', updated_at = :now
              WHERE reservation_id = :id
              """)
          .param("now", Timestamp.from(clock.instant()))
          .param("id", reservationId)
          .update();
      return null;
    });
  }

  @Override
  public int available(String sku) {
    return jdbc.sql("SELECT available FROM inventory.items WHERE sku = :sku")
        .param("sku", sku)
        .query(Integer.class)
        .optional()
        .orElse(0);
  }

  @Override
  public int reserved(String sku) {
    return jdbc.sql("SELECT reserved FROM inventory.items WHERE sku = :sku")
        .param("sku", sku)
        .query(Integer.class)
        .optional()
        .orElse(0);
  }

  private record CheckoutLineQty(String sku, int quantity) {}
}
