"""Real, file-backed SQLite examples; not PostgreSQL integration tests."""
import sqlite3, tempfile, pathlib, unittest, concurrent.futures, threading
SCHEMA = """
CREATE TABLE reservations(seat TEXT PRIMARY KEY, operation TEXT UNIQUE NOT NULL);
CREATE TABLE outbox(event_id TEXT PRIMARY KEY, seat TEXT NOT NULL);
CREATE TABLE processed(event_id TEXT PRIMARY KEY);
CREATE TABLE counters(name TEXT PRIMARY KEY, value INTEGER NOT NULL);
INSERT INTO counters VALUES('reserved',0);
CREATE TABLE items(id INTEGER PRIMARY KEY, created_at INTEGER NOT NULL, payload TEXT NOT NULL);
CREATE INDEX seek_items ON items(created_at DESC,id DESC);
"""
def connect(path):
    c=sqlite3.connect(path,timeout=10,isolation_level=None)
    c.execute("PRAGMA busy_timeout=10000")
    return c
def reserve(c, seat, op, fail=False):
    c.execute("BEGIN IMMEDIATE")
    try:
        prior=c.execute("SELECT seat FROM reservations WHERE operation=?",(op,)).fetchone()
        if prior:
            c.execute("COMMIT")
            return "REPLAY" if prior[0]==seat else "CONFLICT"
        inserted=c.execute("INSERT INTO reservations VALUES(?,?) ON CONFLICT(seat) DO NOTHING",(seat,op)).rowcount
        if not inserted:
            c.execute("COMMIT")
            return "UNAVAILABLE"
        c.execute("INSERT INTO outbox VALUES(?,?)",(op,seat))
        if fail: raise RuntimeError("injected before commit")
        c.execute("COMMIT")
        return "CREATED"
    except BaseException:
        c.execute("ROLLBACK"); raise
def consume(c, event_id, fail=False):
    c.execute("BEGIN IMMEDIATE")
    try:
        n=c.execute("INSERT INTO processed VALUES(?) ON CONFLICT DO NOTHING",(event_id,)).rowcount
        if n: c.execute("UPDATE counters SET value=value+1 WHERE name='reserved'")
        if fail: raise RuntimeError("injected before commit")
        c.execute("COMMIT"); return bool(n)
    except BaseException:
        c.execute("ROLLBACK"); raise
def page(c, cursor=None, limit=3):
    if cursor is None:
        return c.execute("SELECT created_at,id FROM items ORDER BY created_at DESC,id DESC LIMIT ?",(limit,)).fetchall()
    return c.execute("SELECT created_at,id FROM items WHERE (created_at,id)<(?,?) ORDER BY created_at DESC,id DESC LIMIT ?",(*cursor,limit)).fetchall()
class SQLTests(unittest.TestCase):
    def setUp(self):
        self.tmp=tempfile.TemporaryDirectory()
        self.path=pathlib.Path(self.tmp.name)/"db.sqlite"
        self.c=connect(self.path); self.c.executescript(SCHEMA)
    def tearDown(self):
        self.c.close(); self.tmp.cleanup()
    def test_outbox_committed_and_visible_after_reopen(self):
        self.assertEqual(reserve(self.c,"A","x"),"CREATED")
        other=connect(self.path)
        try:
            self.assertEqual(other.execute("SELECT * FROM outbox").fetchall(),[("x","A")])
            self.assertEqual(other.execute("SELECT * FROM reservations").fetchall(),[("A","x")])
        finally: other.close()
    def test_rollback_reservation_and_outbox(self):
        with self.assertRaises(RuntimeError): reserve(self.c,"A","x",True)
        self.assertEqual(self.c.execute("SELECT count(*) FROM reservations").fetchone()[0],0)
        self.assertEqual(self.c.execute("SELECT count(*) FROM outbox").fetchone()[0],0)
        self.assertEqual(reserve(self.c,"A","x"),"CREATED")
    def test_replay_and_conflict(self):
        self.assertEqual(reserve(self.c,"A","x"),"CREATED")
        self.assertEqual(reserve(self.c,"A","x"),"REPLAY")
        self.assertEqual(reserve(self.c,"B","x"),"CONFLICT")
        self.assertEqual(reserve(self.c,"A","y"),"UNAVAILABLE")
    def test_concurrent_distinct_transactions(self):
        barrier=threading.Barrier(12)
        def run(i):
            c=connect(self.path)
            try: barrier.wait(10); return reserve(c,"A",str(i))
            finally: c.close()
        with concurrent.futures.ThreadPoolExecutor(max_workers=12) as pool:
            outcomes=list(pool.map(run,range(12)))
        self.assertEqual(outcomes.count("CREATED"),1)
        self.assertEqual(outcomes.count("UNAVAILABLE"),11)
        self.assertEqual(self.c.execute("SELECT count(*) FROM outbox").fetchone()[0],1)
    def test_consumer_duplicates(self):
        self.assertTrue(consume(self.c,"e"))
        self.assertFalse(consume(self.c,"e"))
        self.assertEqual(self.c.execute("SELECT value FROM counters").fetchone()[0],1)
    def test_consumer_crash_before_commit_redelivery(self):
        with self.assertRaises(RuntimeError): consume(self.c,"e",True)
        self.assertEqual(self.c.execute("SELECT count(*) FROM processed").fetchone()[0],0)
        self.assertEqual(self.c.execute("SELECT value FROM counters").fetchone()[0],0)
        self.assertTrue(consume(self.c,"e"))
        self.assertEqual(self.c.execute("SELECT value FROM counters").fetchone()[0],1)
    def test_cursor_pagination_with_equal_timestamps(self):
        self.c.executemany("INSERT INTO items VALUES(?,?,?)",[(i,i//3,str(i)) for i in range(1,10)])
        last=None; total=[]
        while (result:=page(self.c,last)):
            total.extend(result); last=result[-1]
        self.assertEqual(total,self.c.execute("SELECT created_at,id FROM items ORDER BY created_at DESC,id DESC").fetchall())
        self.assertEqual(len(set(total)),9)
    def test_cursor_insertion_before_boundary(self):
        self.c.executemany("INSERT INTO items VALUES(?,?,?)",[(i,i,str(i)) for i in range(1,7)])
        first=page(self.c); self.c.execute("INSERT INTO items VALUES(20,20,'new')")
        second=page(self.c,first[-1])
        self.assertEqual([x[1] for x in first+second],[6,5,4,3,2,1])
if __name__=="__main__":
    print("SQLite",sqlite3.sqlite_version, flush=True)
    unittest.main(verbosity=2)
