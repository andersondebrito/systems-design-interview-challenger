import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.function.*;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import com.sun.net.httpserver.HttpServer;

public class Labs {
  record Result(int status, String body) {}
  record Operation(String resource, Result response) {}
  // L01: operation IDs are scoped to a trusted caller.
  static final class Booking {
    final Set<String> reserved = new HashSet<>();
    final Map<String,Operation> operations = new HashMap<>();
    synchronized Result reserve(String caller, String key, String seat) {
      String id = caller + "\u0000" + key;
      Operation old = operations.get(id);
      if (old != null)
        return old.resource.equals(seat) ? old.response : new Result(409,"key mismatch");
      Result r = reserved.add(seat) ? new Result(201,"reserved:"+seat)
                                   : new Result(409,"unavailable");
      operations.put(id,new Operation(seat,r));
      return r;
    }
  }
  static final class VersionedCache {
    record Value(long version,String data) {}
    final Map<String,Long> floor = new HashMap<>();
    final Map<String,Value> values = new HashMap<>();
    synchronized void invalidate(String key,long version) {
      floor.merge(key,version,Math::max);
      Value old = values.get(key);
      if(old != null && old.version < floor.get(key)) values.remove(key);
    }
    synchronized boolean fill(String key,long version,String data) {
      long bound = floor.getOrDefault(key,0L);
      Value old = values.get(key);
      if(version < bound || (old != null && version < old.version)) return false;
      floor.put(key,Math.max(bound,version));
      values.put(key,new Value(version,data)); return true;
    }
    synchronized Value get(String key) {return values.get(key);}
  }
  static final class Bucket {
    final double capacity,rate; final LongSupplier now;
    double tokens; long last;
    Bucket(double capacity,double perSecond,LongSupplier clock) {
      if(capacity<=0 || perSecond<=0) throw new IllegalArgumentException();
      this.capacity=capacity;rate=perSecond; now=clock;tokens=capacity;last=now.getAsLong();
    }
    synchronized boolean take() {
      long t=now.getAsLong();
      if(t>last) {tokens=Math.min(capacity,tokens+(t-last)/1e9*rate);last=t;}
      if(tokens<1) return false; tokens--;return true;
    }
  }
  static final class Quota {
    final Map<String,Integer> rights;
    Quota(int cap,Map<String,Integer> rights) {
      if(rights.values().stream().anyMatch(x->x<0) ||
         rights.values().stream().mapToLong(x->x).sum()>cap) throw new IllegalArgumentException();
      this.rights=new HashMap<>(rights);
    }
    synchronized boolean consume(String region) {
      int n=rights.getOrDefault(region,0);
      if(n==0)return false;rights.put(region,n-1);return true;
    }
  }
  record Lease(long token,long expires) {}
  static final class FencedJob {
    long sequence=0, accepted=0; Lease current; String data;
    synchronized Lease acquire(long now,long duration) {
      if(duration<=0) throw new IllegalArgumentException();
      if(current!=null && now<current.expires)return null;
      current=new Lease(++sequence,Math.addExact(now,duration));return current;
    }
    synchronized boolean write(Lease lease,long now,String value) {
      if(current==null || !current.equals(lease) || now>=lease.expires || lease.token<accepted)
        return false;
      accepted=lease.token;data=value;return true;
    }
  }
  static final class FakeProvider {
    final Map<String,Long> captures=new HashMap<>(); boolean loseResponse;
    synchronized void capture(String key,long cents) {
      Long previous=captures.putIfAbsent(key,cents);
      if(previous!=null && previous!=cents)throw new IllegalArgumentException("payload mismatch");
      if(loseResponse){loseResponse=false;throw new CompletionException(new TimeoutException());}
    }
    synchronized Long find(String key){return captures.get(key);}
  }
  static final class Payment {
    final FakeProvider provider; final Map<String,Long> intents=new HashMap<>();
    Payment(FakeProvider p){provider=p;}
    synchronized String capture(String key,long cents) {
      if(cents<=0)throw new IllegalArgumentException("amount");
      Long old=intents.putIfAbsent(key,cents);
      if(old!=null && old!=cents)return "CONFLICT";
      try{provider.capture(key,cents);return "CAPTURED";}
      catch(CompletionException ex){return "UNKNOWN";}
    }
    String reconcile(String key,long cents) {
      Long remote=provider.find(key);
      return remote==null?"UNKNOWN":remote==cents?"CAPTURED":"CONFLICT";
    }
  }
  record Transfer(String from,String to,long cents) {}
  static final class Ledger {
    final Map<String,Long> balances=new HashMap<>();
    final Map<String,Transfer> posted=new HashMap<>();
    synchronized void create(String id,long amount){
      if(amount<0 || balances.putIfAbsent(id,amount)!=null)throw new IllegalArgumentException();
    }
    synchronized boolean transfer(String key,String from,String to,long cents){
      Transfer next=new Transfer(from,to,cents);
      if(posted.containsKey(key))return posted.get(key).equals(next);
      if(cents<=0||from.equals(to)||!balances.containsKey(from)||!balances.containsKey(to)
          ||balances.get(from)<cents)return false;
      long debit=balances.get(from)-cents;
      long credit=Math.addExact(balances.get(to),cents);
      balances.put(from,debit);balances.put(to,credit);posted.put(key,next);return true;
    }
    synchronized long total(){return balances.values().stream().mapToLong(x->x).reduce(0,Math::addExact);}
  }
  record Event(String id,long time,long amount) {}
  static final class Windows {
    final long width,lateness; long watermark=Long.MIN_VALUE;
    final Map<Long,Long> sums=new HashMap<>(); final Set<String> seen=new HashSet<>();
    Windows(long width,long lateness){this.width=width;this.lateness=lateness;}
    synchronized String ingest(Event e){
      if(seen.contains(e.id))return "DUPLICATE";
      long end=Math.addExact(Math.floorDiv(e.time,width)*width,width);
      if(watermark>=Math.addExact(end,lateness))return "LATE";
      sums.merge(end,e.amount,Math::addExact);seen.add(e.id);return "ACCEPTED";
    }
    synchronized void progress(long w){watermark=Math.max(watermark,w);}
  }
  static final class Bulkhead {
    final Semaphore slots; Bulkhead(int n){slots=new Semaphore(n);}
    boolean execute(Runnable task){
      if(!slots.tryAcquire())return false;
      try{task.run();return true;}finally{slots.release();}
    }
  }
  static void check(boolean yes){if(!yes)throw new AssertionError();}
  interface Checked{void run()throws Exception;}
  static int passed=0;
  static void test(String name,Checked t)throws Exception{t.run();passed++;System.out.println("PASS "+name);}
  static List<Boolean> parallel(int n,IntPredicate task)throws Exception{
    try(var pool=Executors.newVirtualThreadPerTaskExecutor()){
      var start=new CountDownLatch(1);var out=new ArrayList<Future<Boolean>>();
      for(int i=0;i<n;i++){int j=i;out.add(pool.submit(()->{start.await();return task.test(j);}));}
      start.countDown();var results=new ArrayList<Boolean>();
      for(var f:out)results.add(f.get(10,TimeUnit.SECONDS));return results;
    }
  }
  public static void main(String[] args)throws Exception{
    test("booking: one winner under concurrent contention",()->{
      var b=new Booking();check(parallel(100,i->b.reserve("user","k"+i,"A1").status==201).stream().filter(x->x).count()==1);
    });
    test("booking: repeat, different payload, caller scope",()->{
      var b=new Booking();var r=b.reserve("u","k","A");check(r.status==201);
      check(b.reserve("u","k","A").equals(r));check(b.reserve("u","k","B").status==409);
      check(b.reserve("v","k","B").status==201);
    });
    test("booking: concurrent same operation returns same result",()->{
      var b=new Booking();check(parallel(64,i->b.reserve("u","same","A").status==201).stream().allMatch(x->x));
      check(b.reserved.size()==1);
    });
    test("booking: real loopback HTTP replay and conflict",()->{
      var b=new Booking();var s=HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(),0),0);
      s.createContext("/reserve",e->{
        try{
          if(!e.getRequestMethod().equals("POST")) {e.sendResponseHeaders(405,-1);return;}
          String key=e.getRequestHeaders().getFirst("Idempotency-Key");
          byte[] bytes=e.getRequestBody().readNBytes(65);
          Result r=(key==null||key.isBlank()||bytes.length==0||bytes.length>64)?
            new Result(400,"invalid"):b.reserve("demo",key,new String(bytes,StandardCharsets.UTF_8));
          byte[] result=r.body.getBytes(StandardCharsets.UTF_8);
          e.sendResponseHeaders(r.status,result.length);e.getResponseBody().write(result);
        }finally{e.close();}
      });s.start();
      try{
        String host=s.getAddress().getAddress() instanceof Inet6Address?"[::1]":"127.0.0.1";
        URI uri=URI.create("http://"+host+":"+s.getAddress().getPort()+"/reserve");
        var client=HttpClient.newHttpClient();
        Function<String,HttpRequest> req=x->HttpRequest.newBuilder(uri).header("Idempotency-Key","K").POST(HttpRequest.BodyPublishers.ofString(x)).build();
        var a=client.send(req.apply("A"),HttpResponse.BodyHandlers.ofString());
        var replay=client.send(req.apply("A"),HttpResponse.BodyHandlers.ofString());
        check(a.statusCode()==201&&replay.statusCode()==201&&a.body().equals(replay.body()));
        check(client.send(req.apply("B"),HttpResponse.BodyHandlers.ofString()).statusCode()==409);
      }finally{s.stop(0);}
    });
    test("cache: stale fill rejected after invalidation",()->{
      var c=new VersionedCache();check(c.fill("a",1,"before"));c.invalidate("a",2);
      check(c.get("a")==null&&!c.fill("a",1,"stale"));check(c.fill("a",2,"after"));
    });
    test("cache: reordered invalidations and stale events",()->{
      var c=new VersionedCache();check(c.fill("a",5,"new"));c.invalidate("a",3);
      check(!c.fill("a",4,"old")&&c.get("a").version==5);
    });
    test("bucket: refill and cap using fake monotonic clock",()->{
      var t=new AtomicLong();var b=new Bucket(2,2,t::get);
      check(b.take()&&b.take()&&!b.take());t.set(499_000_000);check(!b.take());
      t.set(500_000_000);check(b.take()&&!b.take());t.set(100_000_000_000L);check(b.take()&&b.take()&&!b.take());
    });
    test("bucket: concurrent burst is bounded",()->{
      var b=new Bucket(12,1,()->0);check(parallel(100,i->b.take()).stream().filter(x->x).count()==12);
    });
    test("quota: limited allocation across regions",()->{
      var q=new Quota(100,Map.of("A",40,"B",60));
      check(parallel(200,i->q.consume(i%2==0?"A":"B")).stream().filter(x->x).count()==100);
      check(!q.consume("A")&&!q.consume("B"));
    });
    test("fencing: old owner rejected after expiry and takeover",()->{
      var j=new FencedJob();var a=j.acquire(0,5);check(j.acquire(1,5)==null);
      check(j.write(a,1,"first"));check(!j.write(a,5,"expired"));
      var b=j.acquire(5,5);check(b.token>a.token&&j.write(b,6,"second"));
      check(!j.write(a,6,"stale")&&j.data.equals("second"));
    });
    test("payment: lost response after remote commitment",()->{
      var p=new FakeProvider();p.loseResponse=true;var s=new Payment(p);
      check(s.capture("x",700).equals("UNKNOWN"));check(s.reconcile("x",700).equals("CAPTURED"));
      check(s.capture("x",700).equals("CAPTURED")&&p.captures.size()==1);
    });
    test("payment: mismatched payload and unresolved intent",()->{
      var p=new FakeProvider();var s=new Payment(p);
      check(s.reconcile("missing",100).equals("UNKNOWN"));check(s.capture("id",100).equals("CAPTURED"));
      check(s.capture("id",200).equals("CONFLICT")&&p.find("id")==100);
    });
    test("ledger: duplicate operation, mismatch and insufficient funds",()->{
      var l=new Ledger();l.create("a",100);l.create("b",0);
      check(l.transfer("one","a","b",60)&&l.transfer("one","a","b",60));
      check(!l.transfer("one","a","b",59)&&!l.transfer("two","a","b",41));
      check(l.balances.get("a")==40&&l.balances.get("b")==60&&l.total()==100);
    });
    test("ledger: concurrent transfers conserve balance",()->{
      var l=new Ledger();l.create("a",80);l.create("b",0);
      check(parallel(200,i->l.transfer("k"+i,"a","b",1)).stream().filter(x->x).count()==80);
      check(l.total()==80&&l.balances.get("a")==0&&l.posted.size()==80);
    });
    test("ledger: overflow leaves both accounts unchanged",()->{
      var l=new Ledger();l.create("a",1);l.create("b",Long.MAX_VALUE);
      try{l.transfer("x","a","b",1);throw new AssertionError();}catch(ArithmeticException expected){}
      check(l.balances.get("a")==1&&l.balances.get("b")==Long.MAX_VALUE&&l.posted.isEmpty());
    });
    test("windows: duplicate, permitted lateness, closed window",()->{
      var w=new Windows(10,5);check(w.ingest(new Event("a",3,7)).equals("ACCEPTED"));
      check(w.ingest(new Event("a",3,7)).equals("DUPLICATE"));w.progress(12);
      check(w.ingest(new Event("b",4,2)).equals("ACCEPTED"));w.progress(15);
      check(w.ingest(new Event("c",4,5)).equals("LATE")&&w.sums.get(10L)==9);
    });
    test("bulkhead: reject saturated and release after failure",()->{
      var b=new Bulkhead(1);check(b.execute(()->check(!b.execute(()->{}))));
      try{b.execute(()->{throw new IllegalStateException();});throw new AssertionError();}catch(IllegalStateException expected){}
      check(b.execute(()->{}));
    });
    System.out.println("Java tests passed: "+passed);
  }
}
