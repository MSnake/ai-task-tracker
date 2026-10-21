package com.example.calculator.dao.converter;

import java.time.Instant;

import org.springframework.core.convert.converter.Converter;
import org.springframework.data.convert.WritingConverter;

/**
 * Запись {@link Instant} в БД как epoch millis.
 */
@WritingConverter
public class InstantToLongConverter implements Converter<Instant, Long> {

    @Override
    public Long convert(Instant source) {
        return source.toEpochMilli();
    }
}
