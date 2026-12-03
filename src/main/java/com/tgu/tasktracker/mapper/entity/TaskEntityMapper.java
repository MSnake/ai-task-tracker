package com.tgu.tasktracker.mapper.entity;

import com.tgu.tasktracker.dao.model.entity.TaskEntity;
import com.tgu.tasktracker.dao.model.type.TaskIconType;
import com.tgu.tasktracker.model.request.TaskRequestDto;
import com.tgu.tasktracker.model.response.TaskResponseDto;
import com.tgu.tasktracker.utils.TaskKeyUtils;

import org.mapstruct.BeanMapping;
import org.mapstruct.Builder;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;
import org.mapstruct.ReportingPolicy;

/**
 * Маппер задач.
 */
@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface TaskEntityMapper extends BaseEntityMapper<TaskEntity> {

    @BeanMapping(builder = @Builder(disableBuilder = true))
    TaskEntity requestDtoToEntity(TaskRequestDto dto);

    @Mapping(target = "iconUrl", expression = "java(iconUrl(entity))")
    @Mapping(target = "key", expression = "java(key(entity))")
    TaskResponseDto entityToResponseDto(TaskEntity entity);

    /**
     * Копирует редактируемые поля; статус и исполнение меняются только если заданы, иконка не затрагивается.
     */
    @Override
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "createTime", ignore = true)
    @Mapping(target = "createUser", ignore = true)
    @Mapping(target = "lastModifyTime", ignore = true)
    @Mapping(target = "lastModifyUser", ignore = true)
    @Mapping(target = "iconType", ignore = true)
    @Mapping(target = "iconEmoji", ignore = true)
    @Mapping(target = "iconContentType", ignore = true)
    @Mapping(target = "iconData", ignore = true)
    @Mapping(target = "workspaceId", ignore = true)
    @Mapping(target = "workspaceCode", ignore = true)
    @Mapping(target = "number", ignore = true)
    @Mapping(target = "createdByAgent", ignore = true)
    @Mapping(target = "status", nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    @Mapping(target = "aiExecution", nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    @Mapping(target = "aiCheck", nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    @Mapping(target = "agent", nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    @Mapping(target = "agentModel", nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    @Mapping(target = "solution", nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    void patchEntityFromEntity(TaskEntity source, @MappingTarget TaskEntity target);

    /**
     * Ключ задачи {@code TEAM-7}; пусто, если код области или номер неизвестны.
     */
    default String key(TaskEntity entity) {
        if (entity.getWorkspaceCode() == null || entity.getNumber() == null) {
            return null;
        }
        return TaskKeyUtils.format(entity.getWorkspaceCode(), entity.getNumber());
    }

    /**
     * Адрес картинки-иконки; у остальных типов иконок адреса нет.
     */
    default String iconUrl(TaskEntity entity) {
        if (entity.getIconType() != TaskIconType.IMAGE || entity.getId() == null) {
            return null;
        }
        long version = entity.getLastModifyTime() == null ? 0 : entity.getLastModifyTime().toEpochMilli();
        return "/api/v1/task/" + entity.getId() + "/icon?v=" + version;
    }
}
