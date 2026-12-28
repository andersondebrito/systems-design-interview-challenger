package example.booking;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
@Component
@ConditionalOnProperty(prefix="booking.relay",name="enabled",havingValue="true")
public class OutboxRelay {
 private final JdbcTemplate db;
 private final KafkaTemplate<String,String> kafka;
 record Event(UUID id,String seat){}
 public OutboxRelay(JdbcTemplate db,KafkaTemplate<String,String> kafka){this.db=db;this.kafka=kafka;}
 // Demonstration single relay. Multiple replicas may duplicate/reorder; consumer must dedup.
 @Scheduled(fixedDelay=2000)
 public void publish() {
   var events=db.query("SELECT event_id,seat FROM outbox WHERE sent_at IS NULL ORDER BY created_at,event_id LIMIT 20",
      (r,i)->new Event(r.getObject(1,UUID.class),r.getString(2)));
   for(var e:events){
     try {
       kafka.send("reservation-created",e.id().toString(),e.seat()).get(5,TimeUnit.SECONDS);
       db.update("UPDATE outbox SET sent_at=now() WHERE event_id=? AND sent_at IS NULL",e.id());
     } catch(InterruptedException ex){Thread.currentThread().interrupt();return;}
       catch(Exception ex){return;} // keep unsent; real relay needs metrics/backoff/alert
   }
 }
}
