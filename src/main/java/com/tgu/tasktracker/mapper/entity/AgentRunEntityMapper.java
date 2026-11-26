package com.tgu.tasktracker.mapper.entity;

import com.tgu.tasktracker.dao.model.entity.AgentRunEntity;
import com.tgu.tasktracker.model.response.AgentRunResponseDto;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.ReportingPolicy;

/**
 * Маппер запусков агентов.
 */
@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface AgentRunEntityMapper extends BaseEntityMapper<AgentRunEntity> {

    AgentRunResponseDto entityToResponseDto(AgentRunEntity entity);

    @Override
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createTime", ignore = true)
    @Mapping(target = "createUser", ignore = true)
    void patchEntityFromEntity(AgentRunEntity source, @MappingTarget AgentRunEntity target);
}
