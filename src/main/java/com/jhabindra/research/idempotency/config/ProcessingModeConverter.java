package com.jhabindra.research.idempotency.config;

import com.jhabindra.research.idempotency.domain.ProcessingMode;
import org.springframework.core.convert.converter.Converter;
import org.springframework.stereotype.Component;

@Component
public class ProcessingModeConverter implements Converter<String, ProcessingMode> {

    @Override
    public ProcessingMode convert(String source) {
        return ProcessingMode.from(source);
    }
}
