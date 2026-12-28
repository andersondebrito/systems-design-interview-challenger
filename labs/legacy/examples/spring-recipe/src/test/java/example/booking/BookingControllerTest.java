package example.booking;
import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
class BookingControllerTest {
 @Test void mapsStableReplay(){
   BookingService service=mock(BookingService.class);
   when(service.reserve("local-demo","K","A",false)).thenReturn(new BookingService.Result("CREATED","A"));
   var controller=new BookingController(service);
   assertEquals(201,controller.reserve("K",new BookingController.Command("A")).getStatusCode().value());
   verify(service).reserve("local-demo","K","A",false);
   // Mock verifies mapping only, not database atomicity.
 }
}
