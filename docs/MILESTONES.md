# MILESTONES.md — PSD2 Fraud Detection: 3-Week Learning Plan

## Why This Project Exists
PSD2 (EU Payment Services Directive 2) requires banks to detect suspicious patterns in real time
and maintain a full audit trail. Kafka solves this with **event sourcing** (every transaction is
an immutable log entry) and **replayability** (you can re-run fraud rules over historical data).
This is the primary reason EU fintechs choose Kafka over a simple REST queue.

---

## Week 1 — Kafka Wiring: "Can I send a message?"
**Goal:** A transaction sent via REST appears in the consumer log. Nothing more.

Tasks:
- [ ] Start Kafka with `docker-compose up`
- [ ] Create topics `transactions` and `alerts` manually (see KAFKA_SETUP.md)
- [ ] Build Spring Boot app with one producer endpoint: `POST /api/transactions`
- [ ] Write a `@KafkaListener` that logs every message to console

**Definition of Done:** You run `curl -X POST /api/transactions` and see the log line
`Received transaction: userId=u1 amount=150.0 country=DE` in your terminal.

**Why this matters:** You now understand Kafka's core loop — produce → broker → consume.
No fraud logic yet. Just prove the pipe works.

---

## Week 2 — Fraud Logic: "Can I detect something suspicious?"
**Goal:** Consumer detects fraud and writes an alert to the `alerts` topic.

Tasks:
- [ ] Add `Map<String, List<Transaction>>` in-memory state to the consumer
- [ ] Implement Rule 1: >3 transactions from same user, each >100 EUR, within 5 minutes
- [ ] Implement Rule 2: 2 different countries from same user within 10 minutes
- [ ] On detection: produce a JSON alert to the `alerts` topic
- [ ] Persist raw transactions to `transaction_log` table (PSD2 audit requirement)
- [ ] Persist alerts to `fraud_alert` table
- [ ] Add `@Scheduled` cleanup to remove stale in-memory entries every 60 seconds

**Definition of Done:** Send 4 transactions >100 EUR for the same user within 5 minutes.
A row appears in `fraud_alert` table. Check with: `SELECT * FROM fraud_alert;`

---

## Week 3 — React UI: "Can I see alerts in a browser?"
**Goal:** A browser page shows live fraud alerts (via manual polling).

Tasks:
- [ ] Add `GET /api/alerts` endpoint that reads from `fraud_alert` table
- [ ] Add `GET /api/transactions/recent?userId=xxx` for debugging
- [ ] Build React page 1: form to POST a transaction
- [ ] Build React page 2: button to fetch and display alerts table
- [ ] Wire CORS on Spring Boot so React (port 3000) can call backend (port 8080)

**Definition of Done:** You can trigger a fraud alert from the browser form and click
"Refresh Alerts" to see it appear in the table — no page reload, no WebSocket needed.

---

## Tech Stack Reference
| Layer      | Technology              | Version |
|------------|-------------------------|---------|
| Broker     | Apache Kafka (KRaft)    | 3.7     |
| Backend    | Spring Boot             | 3.2     |
| Language   | Java                    | 17      |
| Database   | PostgreSQL              | 15      |
| Frontend   | React                   | 18      |
| Build tool | Maven                   | 3.9     |
