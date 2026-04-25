# DATABASE_SCHEMA.md — PostgreSQL Tables for PSD2 Compliance

## Why PostgreSQL Here (not just Kafka)?
Kafka is your **event log** — fast, ordered, replayable.
PostgreSQL is your **query layer** — the React UI reads alerts from here, not from Kafka.
PSD2 Article 33 requires a permanent, queryable audit trail. Both layers are needed.

---

## Table 1: transaction_log (Audit Trail)
```sql
CREATE TABLE transaction_log (
    transaction_id   VARCHAR(64)    PRIMARY KEY,
    user_id          VARCHAR(64)    NOT NULL,
    amount           NUMERIC(12,2)  NOT NULL,
    country          CHAR(2)        NOT NULL,
    tx_timestamp     BIGINT         NOT NULL,   -- epoch millis from payload
    received_at      TIMESTAMPTZ    DEFAULT now(),
    alert_processed  BOOLEAN        DEFAULT FALSE
);

CREATE INDEX idx_txlog_user_ts ON transaction_log(user_id, tx_timestamp DESC);
```

**`alert_processed` flag** is how we handle at-least-once deduplication:
when the fraud consumer finishes processing a transaction (whether fraud or not),
it sets this flag to `TRUE`. On re-delivery, the consumer checks the flag and skips.

---

## Table 2: fraud_alert
```sql
CREATE TABLE fraud_alert (
    alert_id          UUID           PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id           VARCHAR(64)    NOT NULL,
    rule_triggered    VARCHAR(32)    NOT NULL,   -- 'VELOCITY' | 'GEO_ANOMALY'
    triggering_tx_id  VARCHAR(64)    REFERENCES transaction_log(transaction_id),
    detected_at       TIMESTAMPTZ    DEFAULT now()
);

CREATE UNIQUE INDEX idx_alert_dedup ON fraud_alert(triggering_tx_id, rule_triggered);
```

The **unique index on (triggering_tx_id, rule_triggered)** is your idempotency guard:
if the consumer tries to insert the same alert twice (at-least-once re-delivery),
PostgreSQL throws a unique constraint violation — catch it and ignore it.

---

## JPA Repository: Idempotent Insert
```java
@Repository
public interface FraudAlertRepository extends JpaRepository<FraudAlertEntity, UUID> {

    @Query(value = """
        INSERT INTO fraud_alert (user_id, rule_triggered, triggering_tx_id)
        VALUES (:userId, :rule, :txId)
        ON CONFLICT (triggering_tx_id, rule_triggered) DO NOTHING
        """, nativeQuery = true)
    @Modifying
    void saveIfNotExists(@Param("userId")  String userId,
                         @Param("rule")    String rule,
                         @Param("txId")    String txId);
}
```
`ON CONFLICT DO NOTHING` is the cleanest way to handle duplicates in PostgreSQL.
No try/catch needed. Idempotency in one line of SQL.

---

## Mark Transaction as Processed
```java
// Call this after fraud check completes (success or no fraud found)
@Modifying
@Query("UPDATE TransactionLog t SET t.alertProcessed = true WHERE t.transactionId = :id")
void markProcessed(@Param("id") String transactionId);
```

---

## At-Least-Once Idempotency: The Full Picture

```
Kafka re-delivers tx-001
        ↓
Consumer checks: SELECT alert_processed FROM transaction_log WHERE transaction_id = 'tx-001'
        ↓
If TRUE  → skip (already processed), commit offset
If FALSE → run fraud rules → upsert alert (ON CONFLICT DO NOTHING) → markProcessed
```

This pattern is called **idempotent consumer** — safe to run the same message N times,
the result is always the same. It's a standard pattern in every EU payment system.
