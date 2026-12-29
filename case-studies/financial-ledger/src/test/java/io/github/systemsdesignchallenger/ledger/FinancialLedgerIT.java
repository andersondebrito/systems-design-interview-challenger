package io.github.systemsdesignchallenger.ledger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.systemsdesignchallenger.ledger.application.LedgerService;
import io.github.systemsdesignchallenger.ledger.application.RollbackSwitch;
import io.github.systemsdesignchallenger.ledger.domain.ActorId;
import io.github.systemsdesignchallenger.ledger.domain.IdempotencyKey;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataAccessException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
class FinancialLedgerIT {
  @Container
  @ServiceConnection
  static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18.7");

  @Autowired
  private MockMvc mockMvc;

  @Autowired
  private ObjectMapper mapper;

  @Autowired
  private JdbcClient jdbc;

  @Autowired
  private LedgerService ledger;

  @Autowired
  private RollbackSwitch rollbackSwitch;

  @BeforeEach
  void fundCashA() throws Exception {
    long cash = balance("cash-a");
    if (cash < 2000) {
      postJournal("owner-a", "fund-" + UUID.randomUUID().toString().substring(0, 8), "fund-" + UUID.randomUUID().toString().substring(0, 8),
          "USD", "equity-a", -(2000 - cash), "cash-a", 2000 - cash)
          .andExpect(status().isCreated());
    }
  }

  @Test
  void balancedPostingUpdatesProjectionAndOpenApi() throws Exception {
    long beforeA = balance("cash-a");
    long beforeB = balance("cash-b");
    MvcResult posted = postJournal("owner-a", "post-key-01", "source-post-01", "USD", "cash-a", -250, "cash-b", 250)
        .andExpect(status().isCreated())
        .andReturn();
    assertEquals(beforeA - 250, balance("cash-a"));
    assertEquals(beforeB + 250, balance("cash-b"));
    mockMvc.perform(get("/api/v1/accounts/cash-a/balance").with(httpBasic("owner-b", "test-owner-b-password")))
        .andExpect(status().isNotFound());
    mockMvc.perform(get("/v3/api-docs"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.paths['/api/v1/journals']").exists())
        .andExpect(jsonPath("$.paths['/api/v1/accounts/{id}/entries']").exists());
    UUID journalId = UUID.fromString(mapper.readTree(posted.getResponse().getContentAsString()).get("id").asText());
    mockMvc.perform(get("/api/v1/accounts/cash-a/entries?limit=1").with(httpBasic("owner-a", "test-owner-a-password")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.entries[0].journalId").value(journalId.toString()));
  }

  @Test
  void unbalancedJournalLeavesNoPartialWrites() throws Exception {
    int journals = jdbc.sql("SELECT count(*) FROM journals").query(Integer.class).single();
    int entries = jdbc.sql("SELECT count(*) FROM journal_entries").query(Integer.class).single();
    postJournal("owner-a", "unbal-key-1", "source-unbal-1", "USD", "cash-a", -100, "cash-b", 90)
        .andExpect(status().isBadRequest());
    assertEquals(journals, jdbc.sql("SELECT count(*) FROM journals").query(Integer.class).single());
    assertEquals(entries, jdbc.sql("SELECT count(*) FROM journal_entries").query(Integer.class).single());
  }

  @Test
  void duplicateSourceAndIdempotencyConflict() throws Exception {
    MvcResult first = postJournal("owner-a", "dup-key-001", "source-dup-01", "USD", "cash-a", -50, "cash-b", 50)
        .andExpect(status().isCreated())
        .andReturn();
    String body = first.getResponse().getContentAsString();
    MvcResult replay = postJournal("owner-a", "dup-key-001", "source-dup-01", "USD", "cash-a", -50, "cash-b", 50)
        .andExpect(status().isCreated())
        .andReturn();
    assertEquals(body, replay.getResponse().getContentAsString());
    postJournal("owner-a", "dup-key-001", "source-dup-02", "USD", "cash-a", -50, "cash-b", 50)
        .andExpect(status().isConflict());
    postJournal("owner-a", "dup-key-002", "source-dup-01", "USD", "cash-a", -50, "cash-b", 50)
        .andExpect(status().isConflict());
  }

  @Test
  void concurrentTransfersConserveBalances() throws Exception {
    postJournal("owner-a", "fund-b-key1", "source-fund-b1", "USD", "cash-a", -400, "cash-b", 400)
        .andExpect(status().isCreated());
    long startA = balance("cash-a");
    long startB = balance("cash-b");
    int clients = 8;
    ExecutorService pool = Executors.newFixedThreadPool(clients);
    CountDownLatch start = new CountDownLatch(1);
    AtomicInteger accepted = new AtomicInteger();
    try {
      List<Future<Integer>> futures = new ArrayList<>();
      for (int i = 0; i < clients; i++) {
        int index = i;
        futures.add(pool.submit(() -> {
          start.await(2, TimeUnit.SECONDS);
          boolean fromA = index % 2 == 0;
          return postJournal(
                  "owner-a",
                  "race-key-" + index,
                  "source-race-" + index,
                  "USD",
                  fromA ? "cash-a" : "cash-b",
                  -25,
                  fromA ? "cash-b" : "cash-a",
                  25)
              .andReturn()
              .getResponse()
              .getStatus();
        }));
      }
      start.countDown();
      for (Future<Integer> future : futures) {
        if (future.get(10, TimeUnit.SECONDS) == 201) {
          accepted.incrementAndGet();
        }
      }
      assertEquals(clients, accepted.get());
      assertEquals(startA + startB, balance("cash-a") + balance("cash-b"));
    } finally {
      pool.shutdownNow();
    }
  }

  @Test
  void reversalPostsOnceAndRestoresBalances() throws Exception {
    long beforeA = balance("cash-a");
    long beforeB = balance("cash-b");
    MvcResult posted = postJournal("owner-a", "rev-src-key", "source-rev-001", "USD", "cash-a", -80, "cash-b", 80)
        .andExpect(status().isCreated())
        .andReturn();
    UUID journalId = UUID.fromString(mapper.readTree(posted.getResponse().getContentAsString()).get("id").asText());
    mockMvc.perform(post("/api/v1/journals/" + journalId + "/reverse")
            .with(httpBasic("owner-a", "test-owner-a-password"))
            .header("Idempotency-Key", "rev-key-001"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.reversesJournalId").value(journalId.toString()));
    mockMvc.perform(post("/api/v1/journals/" + journalId + "/reverse")
            .with(httpBasic("owner-a", "test-owner-a-password"))
            .header("Idempotency-Key", "rev-key-002"))
        .andExpect(status().isConflict());
    assertEquals(beforeA, balance("cash-a"));
    assertEquals(beforeB, balance("cash-b"));
  }

  @Test
  void currencyMismatchOverflowAndInsufficientFunds() throws Exception {
    postJournal("owner-a", "ccy-key-001", "source-ccy-001", "USD", "cash-a", -10, "eur-a", 10)
        .andExpect(status().isBadRequest());
    mockMvc.perform(post("/api/v1/journals")
            .with(httpBasic("owner-a", "test-owner-a-password"))
            .header("Idempotency-Key", "bound-key-1")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"sourceId\":\"source-bound-1\",\"currency\":\"USD\",\"entries\":[{\"accountId\":\"cash-a\",\"amountMinor\":-1000001},{\"accountId\":\"cash-b\",\"amountMinor\":1000001}]}"))
        .andExpect(status().isBadRequest());
    long cash = balance("cash-a");
    postJournal("owner-a", "nsf-key-001", "source-nsf-001", "USD", "cash-a", -(cash + 1), "cash-b", cash + 1)
        .andExpect(status().isConflict());
  }

  @Test
  void reconciliationDetectsSyntheticMismatchAndImmutabilityHolds() throws Exception {
    mockMvc.perform(get("/api/v1/ops/reconciliation").with(httpBasic("auditor", "test-auditor-password")))
        .andExpect(status().isOk());
    jdbc.sql("UPDATE account_balances SET balance_minor = balance_minor + 1 WHERE account_id = 'cash-b'").update();
    MvcResult report = mockMvc.perform(get("/api/v1/ops/reconciliation")
            .with(httpBasic("auditor", "test-auditor-password")))
        .andExpect(status().isOk())
        .andReturn();
    JsonNode rows = mapper.readTree(report.getResponse().getContentAsString());
    boolean mismatch = false;
    for (JsonNode row : rows) {
      if ("cash-b".equals(row.get("accountId").asText()) && !row.get("matched").asBoolean()) {
        mismatch = true;
      }
    }
    assertTrue(mismatch);
    jdbc.sql("UPDATE account_balances SET balance_minor = balance_minor - 1 WHERE account_id = 'cash-b'").update();
    assertThrows(DataAccessException.class, () -> jdbc.sql("DELETE FROM journals").update());
    assertThrows(DataAccessException.class, () -> jdbc.sql("UPDATE journal_entries SET amount_minor = 1").update());
  }

  @Test
  void rollbackLeavesNoJournalAndKeysetPagesWithoutDuplicates() throws Exception {
    rollbackSwitch.failNextWrite();
    int journals = jdbc.sql("SELECT count(*) FROM journals").query(Integer.class).single();
    try {
      ledger.post(
          ActorId.parse("owner-a"),
          IdempotencyKey.parse("rollback-1"),
          "source-roll-1",
          "USD",
          List.of(
              new LedgerService.LineRequest("cash-a", -10),
              new LedgerService.LineRequest("cash-b", 10)));
    } catch (IllegalStateException expected) {
      assertEquals("Injected failure before commit", expected.getMessage());
    }
    assertEquals(journals, jdbc.sql("SELECT count(*) FROM journals").query(Integer.class).single());

    for (int i = 0; i < 3; i++) {
      postJournal("owner-a", "page-key-0" + i, "source-page-0" + i, "USD", "cash-a", -5, "cash-b", 5)
          .andExpect(status().isCreated());
    }
    MvcResult first = mockMvc.perform(get("/api/v1/accounts/cash-a/entries?limit=2")
            .with(httpBasic("owner-a", "test-owner-a-password")))
        .andExpect(status().isOk())
        .andReturn();
    JsonNode page = mapper.readTree(first.getResponse().getContentAsString());
    String cursor = page.get("nextCursor").asText();
    MvcResult second = mockMvc.perform(get("/api/v1/accounts/cash-a/entries?limit=2&cursor=" + cursor)
            .with(httpBasic("owner-a", "test-owner-a-password")))
        .andExpect(status().isOk())
        .andReturn();
    JsonNode next = mapper.readTree(second.getResponse().getContentAsString());
    assertTrue(!page.get("entries").get(0).get("id").asText().equals(next.get("entries").get(0).get("id").asText()));
  }

  @Test
  void databaseRejectsUnbalancedDeferredWrite() {
    UUID journalId = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
    jdbc.sql("""
            INSERT INTO journals (id, source_id, actor_id, currency, posted_at)
            VALUES (:id, 'source-db-unb2', 'owner-a', 'USD', now())
            """)
        .param("id", journalId)
        .update();
    assertThrows(DataAccessException.class, () -> jdbc.sql("""
            INSERT INTO journal_entries (id, journal_id, account_id, amount_minor, posted_at)
            VALUES ('cccccccc-cccc-cccc-cccc-cccccccccccc', :journal, 'cash-a', -10, now())
            """)
        .param("journal", journalId)
        .update());
  }

  private org.springframework.test.web.servlet.ResultActions postJournal(
      String user, String key, String source, String currency, String from, long fromAmount, String to, long toAmount)
      throws Exception {
    String password = user.equals("owner-b") ? "test-owner-b-password" : "test-owner-a-password";
    return mockMvc.perform(post("/api/v1/journals")
        .with(httpBasic(user, password))
        .header("Idempotency-Key", key)
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"sourceId\":\"" + source + "\",\"currency\":\"" + currency
            + "\",\"entries\":[{\"accountId\":\"" + from + "\",\"amountMinor\":" + fromAmount
            + "},{\"accountId\":\"" + to + "\",\"amountMinor\":" + toAmount + "}]}"));
  }

  private long balance(String accountId) throws Exception {
    MvcResult result = mockMvc.perform(get("/api/v1/accounts/" + accountId + "/balance")
            .with(httpBasic("auditor", "test-auditor-password")))
        .andExpect(status().isOk())
        .andReturn();
    return mapper.readTree(result.getResponse().getContentAsString()).get("balanceMinor").asLong();
  }
}
