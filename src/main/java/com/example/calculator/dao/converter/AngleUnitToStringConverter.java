package com.example.calculator.dao.converter;

import com.example.calculator.dao.model.type.AngleUnit;

import org.springframework.core.convert.converter.Converter;
import org.springframework.data.convert.WritingConverter;

/**
 * Запись {@link AngleUnit} в БД строкой.
 */
@WritingConverter
public class AngleUnitToStringConverter implements Converter<AngleUnit, String> {

    @Override
    public String convert(AngleUnit source) {
        return source.name();
    }
}
