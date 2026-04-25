# KAFKA_SETUP.md — Local Kafka with Docker (KRaft Mode)

## Why KRaft (no ZooKeeper)?
Kafka 3.x ships with KRaft mode (Kafka Raft metadata) — no ZooKeeper dependency.
For learning, this means **one container instead of two**, simpler config, fewer moving parts.

---

## docker-compose.yml
```yaml
version: "3.9"
services:
  kafka:
    image: confluentinc/cp-kafka:7.6.0
    container_name: kafka
    ports:
      - "9092:9092"
    environment:
      KAFKA_NODE_ID: 1
      KAFKA_PROCESS_ROLES: broker,controller
      KAFKA_LISTENERS: PLAINTEXT://0.0.0.0:9092,CONTROLLER://0.0.0.0:9093
      KAFKA_ADVERTISED_LISTENERS: PLAINTEXT://localhost:9092
      KAFKA_CONTROLLER_QUORUM_VOTERS: 1@localhost:9093
      KAFKA_LISTENER_SECURITY_PROTOCOL_MAP: PLAINTEXT:PLAINTEXT,CONTROLLER:PLAINTEXT
      KAFKA_CONTROLLER_LISTENER_NAMES: CONTROLLER
      KAFKA_OFFSETS_TOPIC_REPLICATION_FACTOR: 1
      CLUSTER_ID: "MkU3OEVBNTcwNTJENDM2Qk"   # any fixed base64 ID for dev

  postgres:
    image: postgres:15
    container_name: postgres
    ports:
      - "5432:5432"
    environment:
      POSTGRES_DB: psd2db
      POSTGRES_USER: psd2user
      POSTGRES_PASSWORD: psd2pass
```

Start everything:
```bash
docker-compose up -d
docker-compose ps   # both containers should show "Up"
```

---

## Create Topics Manually
Kafka does NOT auto-create topics in production. Always create them explicitly.

```bash
# Enter the Kafka container
docker exec -it kafka bash

# Create topics (1 partition, replication=1 is fine for local dev)
kafka-topics --bootstrap-server localhost:9092 --create \
  --topic transactions --partitions 1 --replication-factor 1

kafka-topics --bootstrap-server localhost:9092 --create \
  --topic alerts --partitions 1 --replication-factor 1

# Verify
kafka-topics --bootstrap-server localhost:9092 --list
```

---

## Key Config Explained

### `acks=1` (Producer)
The broker acknowledges the message as soon as the **leader partition** writes it to its log.
- Fast enough for fraud detection (sub-millisecond ack)
- Risk: if leader crashes before replication, message is lost — acceptable for dev, but use `acks=all` in prod

### `auto.offset.reset=earliest` (Consumer)
When a new consumer group starts, it reads **from the beginning** of the topic.
- Critical for PSD2: if your fraud consumer restarts, it replays all unprocessed transactions
- Change to `latest` only if you never want to process past events

### `group.id=fraud-consumer-group`
All instances with the same group share partitions. Since you have 1 partition, only 1 instance
reads at a time. This is fine for Week 1–3. No need to understand rebalancing yet.

---

## Verify the Pipeline Works (Week 1 Smoke Test)
```bash
# Terminal 1 — watch the transactions topic
docker exec -it kafka \
  kafka-console-consumer --bootstrap-server localhost:9092 \
  --topic transactions --from-beginning

# Terminal 2 — produce a test message
docker exec -it kafka \
  kafka-console-producer --bootstrap-server localhost:9092 \
  --topic transactions
> {"userId":"u1","amount":150.0,"country":"DE"}
```
You should see the message appear in Terminal 1. If not — check TROUBLESHOOTING.md.
