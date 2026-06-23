package com.jhabindra.research.idempotency;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class IdempotentPaymentDemoApplication {

    public static void main(String[] args) {
        SpringApplication.run(IdempotentPaymentDemoApplication.class, args);
    }
}
