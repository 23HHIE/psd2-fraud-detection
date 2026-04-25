package com.psd2.fraud.producer;

import com.psd2.fraud.model.Transaction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

@Service
public class TransactionProducer {

    private static final Logger log = LoggerFactory.getLogger(TransactionProducer.class);
    private static final String TOPIC = "transactions";

    private final KafkaTemplate<String, Transaction> kafka;

    public TransactionProducer(KafkaTemplate<String, Transaction> kafka) {
        this.kafka = kafka;
    }

    public void send(Transaction tx) {
        // key = userId so all transactions for the same user land on the same partition (ordering guarantee)
        kafka.send(TOPIC, tx.userId(), tx)
             .whenComplete((result, ex) -> {
                 if (ex != null) {
                     log.error("Send failed for user {}: {}", tx.userId(), ex.getMessage());
                 } else {
                     log.info("Sent tx {} offset={}", tx.transactionId(),
                              result.getRecordMetadata().offset());
                 }
             });
    }
}
