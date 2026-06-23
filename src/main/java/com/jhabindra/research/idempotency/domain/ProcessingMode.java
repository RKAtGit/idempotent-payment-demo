package com.jhabindra.research.idempotency.domain;

import com.fasterxml.jackson.annotation.JsonValue;

import java.util.Arrays;

public enum ProcessingMode {
    NON_IDEMPOTENT("non_idempotent"),
    IDEMPOTENT("idempotent");

    private final String value;

    ProcessingMode(String value) {
        this.value = value;
    }

    @JsonValue
    public String value() {
        return value;
    }

    public static ProcessingMode from(String value) {
        if (value == null) {
            throw new IllegalArgumentException("Processing mode is required");
        }
        return Arrays.stream(values())
                .filter(mode -> mode.value.equalsIgnoreCase(value.trim()))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "Unsupported mode '" + value + "'. Use non_idempotent or idempotent"));
    }
}
