package com.psd2.fraud.model;

public record Transaction(
    String transactionId,
    String userId,
    double amount,
    String country,
    long   timestamp
) {}
