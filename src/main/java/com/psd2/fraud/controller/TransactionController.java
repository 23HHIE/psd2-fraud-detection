package com.psd2.fraud.controller;

import com.psd2.fraud.model.Transaction;
import com.psd2.fraud.producer.TransactionProducer;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class TransactionController {

    private final TransactionProducer producer;

    public TransactionController(TransactionProducer producer) {
        this.producer = producer;
    }

    @PostMapping("/transactions")
    public ResponseEntity<String> submit(@RequestBody Transaction tx) {
        producer.send(tx);
        return ResponseEntity.accepted().body("queued: " + tx.transactionId());
    }
}
