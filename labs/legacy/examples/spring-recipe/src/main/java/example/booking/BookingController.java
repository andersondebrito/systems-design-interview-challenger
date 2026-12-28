package example.booking;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
@RestController
public class BookingController {
 private final BookingService service;
 public BookingController(BookingService service){this.service=service;}
 public record Command(String seat){}
 // DEMO ONLY: constant caller, local bind; replace with verified identity before exposing.
 @PostMapping("/reservations")
 public ResponseEntity<BookingService.Result> reserve(@RequestHeader("Idempotency-Key") String key,
                                                     @RequestBody Command command){
    try{
      var result=service.reserve("local-demo",key,command.seat(),false);
      return ResponseEntity.status(result.status().equals("CREATED")?201:409).body(result);
    }catch(IllegalArgumentException ex){return ResponseEntity.badRequest().build();}
 }
}
