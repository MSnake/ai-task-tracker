package com.example.calculator.dao.converter;

import com.example.calculator.dao.model.type.AngleUnit;

import org.springframework.core.convert.converter.Converter;
import org.springframework.data.convert.ReadingConverter;

/**
 * Чтение {@link AngleUnit} из строки БД.
 */
@ReadingConverter
public class StringToAngleUnitConverter implements Converter<String, AngleUnit> {

    @Override
    public AngleUnit convert(String source) {
        return AngleUnit.valueOf(source);
    }
}
