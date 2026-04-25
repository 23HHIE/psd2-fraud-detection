# SPRING_BOOT_CONSUMER_FRAUD.md — Fraud Detection Consumer

## How At-Least-Once Works Here
Spring Kafka commits offsets **after** your listener method returns successfully.
If the app crashes mid-processing, Kafka re-delivers the same message. This means:
- You **will** process some transactions twice — that's expected
- The DB layer handles deduplication (see DATABASE_SCHEMA.md)

---

## application.yml additions (consumer)
```yaml
spring:
  kafka:
    consumer:
      group-id: fraud-consumer-group
      auto-offset-reset: earliest
      key-deserializer: org.apache.kafka.common.serialization.StringDeserializer
      value-deserializer: org.springframework.kafka.support.serializer.JsonDeserializer
      properties:
        spring.json.trusted.packages: "com.example.psd2.model"
```

---

## In-Memory State (the simplest approach for Week 2)
```java
@Service
public class FraudDetectionService {

    // userId → list of recent transactions (last 10 min)
    private final Map<String, List<Transaction>> userHistory =
        new ConcurrentHashMap<>();

    public void record(Transaction tx) {
        userHistory.computeIfAbsent(tx.userId(), k -> new ArrayList<>()).add(tx);
    }

    public boolean isVelocityFraud(String userId) {
        long fiveMinAgo = System.currentTimeMillis() - (5 * 60 * 1000);
        List<Transaction> recent = userHistory.getOrDefault(userId, List.of())
            .stream()
            .filter(t -> t.timestamp() > fiveMinAgo && t.amount() > 100)
            .toList();
        return recent.size() > 3;
    }

    public boolean isGeoFraud(String userId) {
        long tenMinAgo = System.currentTimeMillis() - (10 * 60 * 1000);
        long distinctCountries = userHistory.getOrDefault(userId, List.of())
            .stream()
            .filter(t -> t.timestamp() > tenMinAgo)
            .map(Transaction::country)
            .distinct().count();
        return distinctCountries >= 2;
    }
}
```

---

## Scheduled Cleanup (prevents memory leak)
```java
@Scheduled(fixedDelay = 60_000)   // every 60 seconds
public void evictStaleEntries() {
    long cutoff = System.currentTimeMillis() - (10 * 60 * 1000);
    userHistory.values().forEach(list -> list.removeIf(t -> t.timestamp() < cutoff));
    userHistory.entrySet().removeIf(e -> e.getValue().isEmpty());
    log.info("Eviction done. Active users tracked: {}", userHistory.size());
}
```
Add `@EnableScheduling` on your `@SpringBootApplication` class.

---

## Kafka Listener + Alert Producer
```java
@Component
public class FraudConsumer {

    private final FraudDetectionService detector;
    private final KafkaTemplate<String, FraudAlert> alertKafka;
    private final FraudAlertRepository alertRepo;

    @KafkaListener(topics = "transactions", groupId = "fraud-consumer-group")
    public void consume(Transaction tx) {
        log.info("Received transaction: userId={} amount={} country={}",
                  tx.userId(), tx.amount(), tx.country());

        detector.record(tx);

        String ruleTriggered = null;
        if (detector.isVelocityFraud(tx.userId()))   ruleTriggered = "VELOCITY";
        else if (detector.isGeoFraud(tx.userId()))   ruleTriggered = "GEO_ANOMALY";

        if (ruleTriggered != null) {
            FraudAlert alert = new FraudAlert(tx.userId(), ruleTriggered,
                                              tx.transactionId(), Instant.now());
            alertKafka.send("alerts", tx.userId(), alert);
            alertRepo.saveIfNotExists(alert);   // idempotent insert — see DB schema
            log.warn("FRAUD DETECTED userId={} rule={}", tx.userId(), ruleTriggered);
        }
    }
}
```

---

## FraudAlert Model
```java
public record FraudAlert(
    String userId,
    String rule,              // "VELOCITY" | "GEO_ANOMALY"
    String triggeringTxId,
    Instant detectedAt
) {}
```

---

## Why In-Memory Map (not Redis) for Week 2?
A `ConcurrentHashMap` is enough to learn the fraud logic without adding infrastructure.
In production you'd use Redis or Kafka Streams state stores so the state survives restarts.
That's a Week 6+ topic. Don't over-engineer now.
