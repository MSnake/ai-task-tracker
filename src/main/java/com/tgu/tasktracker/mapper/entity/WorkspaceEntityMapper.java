package com.tgu.tasktracker.mapper.entity;

import com.tgu.tasktracker.dao.model.entity.WorkspaceEntity;
import com.tgu.tasktracker.model.request.WorkspaceRequestDto;
import com.tgu.tasktracker.model.response.WorkspaceResponseDto;

import org.mapstruct.BeanMapping;
import org.mapstruct.Builder;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;
import org.mapstruct.ReportingPolicy;

/**
 * Маппер рабочих областей.
 */
@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface WorkspaceEntityMapper extends BaseEntityMapper<WorkspaceEntity> {

    @BeanMapping(builder = @Builder(disableBuilder = true))
    WorkspaceEntity requestDtoToEntity(WorkspaceRequestDto dto);

    @Mapping(target = "tasksCount", expression = "java(entity.getTasksCount() == null ? 0L : entity.getTasksCount())")
    WorkspaceResponseDto entityToResponseDto(WorkspaceEntity entity);

    /**
     * Копирует редактируемые поля; код, счётчик номеров и аудит не меняются, пустые значения игнорируются.
     */
    @Override
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "code", ignore = true)
    @Mapping(target = "nextNumber", ignore = true)
    @Mapping(target = "tasksCount", ignore = true)
    @Mapping(target = "isDefault", ignore = true)
    @Mapping(target = "createTime", ignore = true)
    @Mapping(target = "createUser", ignore = true)
    @Mapping(target = "lastModifyTime", ignore = true)
    @Mapping(target = "lastModifyUser", ignore = true)
    @BeanMapping(nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    void patchEntityFromEntity(WorkspaceEntity source, @MappingTarget WorkspaceEntity target);
}
