package com.tgu.tasktracker.mapper.entity;

import com.tgu.tasktracker.dao.model.entity.TaskArtifactEntity;
import com.tgu.tasktracker.dao.model.type.TaskArtifactType;
import com.tgu.tasktracker.model.response.TaskArtifactResponseDto;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

/**
 * Маппер артефактов задач.
 */
@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface TaskArtifactEntityMapper {

    @Mapping(target = "url", expression = "java(url(entity))")
    TaskArtifactResponseDto entityToResponseDto(TaskArtifactEntity entity);

    /**
     * Для файла — путь скачивания, для ссылки — адрес web-ресурса.
     */
    default String url(TaskArtifactEntity entity) {
        return entity.getType() == TaskArtifactType.FILE
                ? "/api/v1/task/" + entity.getTaskId() + "/artifact/" + entity.getId() + "/download"
                : entity.getUrl();
    }
}
