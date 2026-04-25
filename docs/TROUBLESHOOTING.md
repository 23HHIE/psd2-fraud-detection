# TROUBLESHOOTING.md — 4 Errors Every Junior Will Hit

---

## Error 1: "Connection refused" to localhost:9092

**Symptom**
```
org.apache.kafka.common.errors.TimeoutException: 
  Topic transactions not present in metadata after 60000 ms.
```
or Spring Boot fails to start with `Connection refused: localhost/127.0.0.1:9092`.

**Cause:** Kafka container is not running.

**Fix**
```bash
# Check container status
docker-compose ps

# If kafka shows "Exit" or is missing:
docker-compose up -d kafka

# Wait 10 seconds, then verify broker is ready:
docker exec kafka kafka-topics --bootstrap-server localhost:9092 --list
```
**Rule:** Always start Kafka before your Spring Boot app. Make it a habit:
`docker-compose up -d` first, app second.

---

## Error 2: "Unknown topic or partition"

**Symptom**
```
WARN  [Producer] Got error produce response with correlation id 5 on topic-partition
      transactions-0: UNKNOWN_TOPIC_OR_PARTITION
```

**Cause:** The topic does not exist. Kafka does NOT auto-create topics by default in production
config (and `confluentinc/cp-kafka` image has `auto.create.topics.enable=false`).

**Fix — create topics manually:**
```bash
docker exec kafka kafka-topics --bootstrap-server localhost:9092 \
  --create --topic transactions --partitions 1 --replication-factor 1

docker exec kafka kafka-topics --bootstrap-server localhost:9092 \
  --create --topic alerts --partitions 1 --replication-factor 1
```

**Alternative (dev only):** Add to docker-compose environment:
```yaml
KAFKA_AUTO_CREATE_TOPICS_ENABLE: "true"
```
Don't use this in production — you want explicit control over topic configs.

---

## Error 3: Consumer Not Receiving Messages

**Symptom:** Producer sends successfully (you see offset logged), but `@KafkaListener` never fires.

**Cause A — Wrong group.id:**
If you change `group.id` in config, Kafka treats it as a brand-new consumer.
With `auto.offset.reset=latest`, it starts from the END of the topic and misses old messages.

**Fix A:**
```yaml
spring.kafka.consumer.auto-offset-reset: earliest
```
Then delete the old consumer group so it resets:
```bash
docker exec kafka kafka-consumer-groups --bootstrap-server localhost:9092 \
  --group fraud-consumer-group --delete
```
Restart Spring Boot — it will now read from the beginning.

**Cause B — Deserialization mismatch:**
Producer sends `JsonSerializer`, consumer uses `StringDeserializer`.

**Fix B:** Ensure application.yml has:
```yaml
spring.kafka.consumer.value-deserializer: 
  org.springframework.kafka.support.serializer.JsonDeserializer
spring.kafka.consumer.properties:
  spring.json.trusted.packages: "com.example.psd2.model"
```

---

## Error 4: Duplicate Alerts in the Database

**Symptom:** The same fraud alert appears 2–3 times in the `fraud_alert` table.

**Cause:** This is **expected behavior** with at-least-once delivery. Kafka re-delivers a message
when:
- The consumer crashes after processing but before committing the offset
- Network hiccup causes a rebalance

**This is not a bug — it's a known Kafka trade-off.** At-least-once means "never lose a message,
but you might see it twice." Exactly-once is more complex (not covered here).

**Fix — idempotent insert with `ON CONFLICT DO NOTHING`:**
```sql
INSERT INTO fraud_alert (user_id, rule_triggered, triggering_tx_id)
VALUES ('u1', 'VELOCITY', 'tx-001')
ON CONFLICT (triggering_tx_id, rule_triggered) DO NOTHING;
```
This requires the unique index defined in DATABASE_SCHEMA.md:
```sql
CREATE UNIQUE INDEX idx_alert_dedup ON fraud_alert(triggering_tx_id, rule_triggered);
```

**Mental model:** Your consumer should be **idempotent** — running it twice on the same message
produces the same result as running it once. This is the standard pattern in all EU payment
systems. Every senior engineer you work with will ask "is this operation idempotent?" — now
you know what they mean.

---

## Quick Diagnostic Checklist
```
[ ] docker-compose ps  → both kafka + postgres show "Up"
[ ] kafka-topics --list → transactions and alerts exist
[ ] Spring Boot log shows "Started FraudApplication" (no connection errors)
[ ] POST /api/transactions returns HTTP 202
[ ] Consumer log shows "Received transaction: userId=..."
[ ] SELECT * FROM transaction_log;  → row exists
[ ] 4+ velocity transactions sent → SELECT * FROM fraud_alert;  → row exists
```
