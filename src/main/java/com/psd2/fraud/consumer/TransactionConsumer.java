package com.psd2.fraud.consumer;

import com.psd2.fraud.model.Transaction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class TransactionConsumer {

    private static final Logger log = LoggerFactory.getLogger(TransactionConsumer.class);

    @KafkaListener(topics = "transactions", groupId = "fraud-consumer-group")
    public void consume(Transaction tx) {
        log.info("Received transaction: userId={} amount={} country={}",
                 tx.userId(), tx.amount(), tx.country());
    }
}
