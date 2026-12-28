package example.booking;
import java.util.concurrent.*;
import java.util.List;
import java.util.ArrayList;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import static org.junit.jupiter.api.Assertions.*;
@Testcontainers
@SpringBootTest
class BookingIntegrationTest {
 @Container @ServiceConnection
 static final PostgreSQLContainer<?> db = new PostgreSQLContainer<>("postgres:17");
 @Autowired BookingService service;
 @Autowired JdbcTemplate jdbc;
 @BeforeEach void reset(){jdbc.update("DELETE FROM outbox");jdbc.update("DELETE FROM reservations");jdbc.update("DELETE FROM operations");}
 int rows(String table){return jdbc.queryForObject("SELECT count(*) FROM "+table,Integer.class);}
 @Test void rollbackAndReplay(){
   assertThrows(IllegalStateException.class,()->service.reserve("u","x","A",true));
   assertEquals(0,rows("operations"));assertEquals(0,rows("reservations"));assertEquals(0,rows("outbox"));
   assertEquals("CREATED",service.reserve("u","x","A",false).status());
   assertEquals("CREATED",service.reserve("u","x","A",false).status());
   assertEquals("KEY_CONFLICT",service.reserve("u","x","B",false).status());
   assertEquals(1,rows("reservations"));assertEquals(1,rows("outbox"));
 }
 @Test void oneWinnerInIndependentTransactions()throws Exception{
   try(var pool=Executors.newVirtualThreadPerTaskExecutor()){
     var start=new CountDownLatch(1);
     List<Future<BookingService.Result>> results=new ArrayList<>();
     for(int i=0;i<16;i++){String key="k"+i;results.add(pool.submit(()->{start.await();return service.reserve("u",key,"A",false);}));}
     start.countDown();int winners=0;
     for(var r:results)if(r.get(20,TimeUnit.SECONDS).status().equals("CREATED"))winners++;
     assertEquals(1,winners);assertEquals(1,rows("reservations"));assertEquals(1,rows("outbox"));
   }
 }
}
