# API_SPEC.md — REST Endpoints

## Base URL
`http://localhost:8080/api`

---

## POST /transactions
Submit a new payment transaction. Persists to DB and publishes to `transactions` Kafka topic.

**Request Body**
```json
{
  "transactionId": "tx-uuid-001",
  "userId":        "u1",
  "amount":        150.00,
  "country":       "DE",
  "timestamp":     1714000000000
}
```

| Field           | Type    | Required | Notes                              |
|-----------------|---------|----------|------------------------------------|
| `transactionId` | string  | yes      | UUID, caller-generated             |
| `userId`        | string  | yes      | Any string identifier              |
| `amount`        | number  | yes      | EUR, decimal                       |
| `country`       | string  | yes      | ISO-3166 alpha-2 (`DE`, `FR`, ...) |
| `timestamp`     | long    | yes      | Epoch milliseconds                 |

**Response**
```
HTTP 202 Accepted
"queued: tx-uuid-001"
```

**Error Responses**
```
HTTP 400  — missing required field
HTTP 409  — duplicate transactionId (already in transaction_log)
HTTP 503  — Kafka unavailable (producer send failed)
```

---

## GET /alerts
Returns all fraud alerts from the `fraud_alert` table, ordered by `detected_at` descending.
Used by the React "View Alerts" page.

**Response**
```json
[
  {
    "alertId":        "8f3a1b2c-...",
    "userId":         "u1",
    "ruleTriggered":  "VELOCITY",
    "triggeringTxId": "tx-uuid-004",
    "detectedAt":     "2024-04-25T14:32:10Z"
  }
]
```

**Spring Controller Snippet**
```java
@GetMapping("/alerts")
public List<FraudAlertDto> getAlerts() {
    return alertRepo.findAllByOrderByDetectedAtDesc()
                    .stream()
                    .map(FraudAlertDto::from)
                    .toList();
}
```

---

## GET /transactions/recent?userId=xxx
Debug endpoint — useful during Week 2 to verify transactions are being stored.
Returns the last 20 transactions for a given user, ordered by `tx_timestamp` descending.

**Query Parameter**

| Param    | Required | Example |
|----------|----------|---------|
| `userId` | yes      | `u1`    |

**Response**
```json
[
  {
    "transactionId": "tx-uuid-004",
    "userId":        "u1",
    "amount":        150.00,
    "country":       "DE",
    "txTimestamp":   1714000240000,
    "alertProcessed": true
  }
]
```

**Spring Controller Snippet**
```java
@GetMapping("/transactions/recent")
public List<TransactionLogDto> recent(@RequestParam String userId) {
    return txLogRepo.findTop20ByUserIdOrderByTxTimestampDesc(userId)
                    .stream()
                    .map(TransactionLogDto::from)
                    .toList();
}
```

---

## curl Quick Reference
```bash
# Submit a transaction
curl -X POST http://localhost:8080/api/transactions \
  -H "Content-Type: application/json" \
  -d '{"transactionId":"tx-001","userId":"u1","amount":150,"country":"DE","timestamp":1714000000000}'

# Fetch all alerts
curl http://localhost:8080/api/alerts

# Debug: recent transactions for u1
curl "http://localhost:8080/api/transactions/recent?userId=u1"
```
