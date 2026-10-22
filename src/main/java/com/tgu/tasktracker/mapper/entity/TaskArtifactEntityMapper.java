package com.tgu.tasktracker.mapper.entity;

import java.util.Objects;

import com.tgu.tasktracker.dao.model.entity.TaskArtifactEntity;
import com.tgu.tasktracker.dao.model.type.TaskArtifactType;
import com.tgu.tasktracker.model.response.TaskArtifactResponseDto;
import com.tgu.tasktracker.utils.validator.ArtifactValidator;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

/**
 * Маппер артефактов задач.
 */
@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface TaskArtifactEntityMapper {

    @Mapping(target = "url", expression = "java(url(entity))")
    @Mapping(target = "viewUrl", expression = "java(viewUrl(entity))")
    TaskArtifactResponseDto entityToResponseDto(TaskArtifactEntity entity);

    /**
     * Путь просмотра без скачивания; {@code null} для ссылок и файлов, которые нельзя открыть в браузере.
     */
    default String viewUrl(TaskArtifactEntity entity) {
        return entity.getType() == TaskArtifactType.FILE && Objects.nonNull(ArtifactValidator.viewContentType(entity.getName()))
                ? "/api/v1/task/" + entity.getTaskId() + "/artifact/" + entity.getId() + "/view"
                : null;
    }

    /**
     * Для файла — путь скачивания, для ссылки — адрес web-ресурса.
     */
    default String url(TaskArtifactEntity entity) {
        return entity.getType() == TaskArtifactType.FILE
                ? "/api/v1/task/" + entity.getTaskId() + "/artifact/" + entity.getId() + "/download"
                : entity.getUrl();
    }
}
