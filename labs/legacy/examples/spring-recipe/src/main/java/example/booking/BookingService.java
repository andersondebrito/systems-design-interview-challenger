package example.booking;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
@Service
public class BookingService {
 private final JdbcTemplate db;
 public BookingService(JdbcTemplate db){this.db=db;}
 public record Result(String status,String seat) {}
 @Transactional
 public Result reserve(String caller,String operation,String seat,boolean failBeforeCommit){
   if(caller==null||operation==null||seat==null||operation.isBlank()||seat.isBlank()||
      operation.length()>100||seat.length()>100)throw new IllegalArgumentException("Invalid input");
   int acquired=db.update("""
       INSERT INTO operations(caller_id,operation_key,seat,status)
       VALUES (?,?,?,'PENDING') ON CONFLICT DO NOTHING
       """,caller,operation,seat);
   if(acquired==0){
      return db.queryForObject("SELECT seat,status FROM operations WHERE caller_id=? AND operation_key=?",
          (r,i)->r.getString("seat").equals(seat)?new Result(r.getString("status"),seat):
              new Result("KEY_CONFLICT",seat),caller,operation);
   }
   int inserted=db.update("INSERT INTO reservations(seat,caller_id,operation_key) VALUES (?,?,?) ON CONFLICT DO NOTHING",
       seat,caller,operation);
   String status=inserted==1?"CREATED":"UNAVAILABLE";
   if(inserted==1)db.update("INSERT INTO outbox(event_id,seat) VALUES (?,?)",UUID.randomUUID(),seat);
   db.update("UPDATE operations SET status=? WHERE caller_id=? AND operation_key=?",status,caller,operation);
   if(failBeforeCommit)throw new IllegalStateException("Injected failure");
   return new Result(status,seat);
 }
}
