package com.tgu.tasktracker.mapper.entity;

import com.tgu.tasktracker.dao.model.entity.TaskCommentEntity;
import com.tgu.tasktracker.model.request.TaskCommentRequestDto;
import com.tgu.tasktracker.model.response.TaskCommentResponseDto;

import org.mapstruct.BeanMapping;
import org.mapstruct.Builder;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.ReportingPolicy;

/**
 * Маппер комментариев к задачам.
 */
@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface TaskCommentEntityMapper extends BaseEntityMapper<TaskCommentEntity> {

    @BeanMapping(builder = @Builder(disableBuilder = true))
    TaskCommentEntity requestDtoToEntity(TaskCommentRequestDto dto);

    TaskCommentResponseDto entityToResponseDto(TaskCommentEntity entity);

    @Override
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createTime", ignore = true)
    @Mapping(target = "createUser", ignore = true)
    @Mapping(target = "taskId", ignore = true)
    void patchEntityFromEntity(TaskCommentEntity source, @MappingTarget TaskCommentEntity target);
}
