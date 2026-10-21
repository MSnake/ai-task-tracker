package com.example.calculator.mapper.entity;

import com.example.calculator.dao.model.entity.CalculationHistoryEntity;
import com.example.calculator.model.request.CalculationRequestDto;
import com.example.calculator.model.response.CalculationResponseDto;
import com.example.calculator.model.response.HistoryItemResponseDto;

import org.mapstruct.BeanMapping;
import org.mapstruct.Builder;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

/**
 * Маппер истории вычислений.
 */
@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface CalculationHistoryEntityMapper extends BaseEntityMapper<CalculationHistoryEntity> {

    @BeanMapping(builder = @Builder(disableBuilder = true))
    CalculationHistoryEntity requestDtoToEntity(CalculationRequestDto dto);

    CalculationResponseDto entityToResponseDto(CalculationHistoryEntity entity);

    @Mapping(target = "createdAt", source = "createTime")
    HistoryItemResponseDto entityToHistoryItemDto(CalculationHistoryEntity entity);

    @Override
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createTime", ignore = true)
    @Mapping(target = "createUser", ignore = true)
    void patchEntityFromEntity(CalculationHistoryEntity source, @org.mapstruct.MappingTarget CalculationHistoryEntity target);
}
