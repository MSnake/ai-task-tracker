package com.tgu.tasktracker.dao.converter;

import java.time.Instant;

import org.springframework.core.convert.converter.Converter;
import org.springframework.data.convert.ReadingConverter;

/**
 * Чтение {@link Instant} из epoch millis БД.
 */
@ReadingConverter
public class LongToInstantConverter implements Converter<Long, Instant> {

    @Override
    public Instant convert(Long source) {
        return Instant.ofEpochMilli(source);
    }
}
