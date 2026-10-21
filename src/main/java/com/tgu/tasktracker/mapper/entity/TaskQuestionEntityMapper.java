package com.tgu.tasktracker.mapper.entity;

import com.tgu.tasktracker.dao.model.entity.TaskQuestionEntity;
import com.tgu.tasktracker.model.request.TaskQuestionRequestDto;
import com.tgu.tasktracker.model.response.TaskQuestionResponseDto;

import org.mapstruct.BeanMapping;
import org.mapstruct.Builder;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.ReportingPolicy;

/**
 * Маппер вопросов задач.
 */
@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface TaskQuestionEntityMapper extends BaseEntityMapper<TaskQuestionEntity> {

    @BeanMapping(builder = @Builder(disableBuilder = true))
    TaskQuestionEntity requestDtoToEntity(TaskQuestionRequestDto dto);

    TaskQuestionResponseDto entityToResponseDto(TaskQuestionEntity entity);

    @Override
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createTime", ignore = true)
    @Mapping(target = "createUser", ignore = true)
    @Mapping(target = "taskId", ignore = true)
    void patchEntityFromEntity(TaskQuestionEntity source, @MappingTarget TaskQuestionEntity target);
}
