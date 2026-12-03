package com.tgu.tasktracker.mapper.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.tgu.tasktracker.dao.model.entity.WorkspaceEntity;
import com.tgu.tasktracker.model.request.WorkspaceRequestDto;
import com.tgu.tasktracker.model.response.WorkspaceResponseDto;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Класс WorkspaceEntityMapper")
class WorkspaceEntityMapperTest {

    private final WorkspaceEntityMapper mapper = new WorkspaceEntityMapperImpl();

    @Test
    @DisplayName("Запрос превращается в сущность с кодом и флагами")
    void testRequestToEntity() {
        WorkspaceRequestDto dto = new WorkspaceRequestDto();
        dto.setCode("TEAM");
        dto.setName("Команда");
        dto.setAiExecution(true);
        dto.setAiCheck(true);
        dto.setIsDefault(true);

        WorkspaceEntity entity = mapper.requestDtoToEntity(dto);

        assertEquals("TEAM", entity.getCode());
        assertEquals(Boolean.TRUE, entity.getAiExecution());
        assertEquals(Boolean.TRUE, entity.getAiCheck());
        assertEquals(Boolean.TRUE, entity.getIsDefault());
    }

    @Test
    @DisplayName("Ответ без числа задач получает 0, счётчик номеров наружу не отдаётся")
    void testEntityToResponse() {
        WorkspaceEntity entity = WorkspaceEntity.builder().code("TEAM").name("Команда").nextNumber(7L).build();

        WorkspaceResponseDto dto = mapper.entityToResponseDto(entity);

        assertEquals(0L, dto.getTasksCount());
        assertEquals("TEAM", dto.getCode());
    }

    @Test
    @DisplayName("Патч не меняет код, счётчик и флаг по умолчанию и игнорирует пустые значения")
    void testPatch() {
        WorkspaceEntity target = WorkspaceEntity.builder().code("TEAM").name("Старое").description("Описание")
                .nextNumber(5L).isDefault(true).aiExecution(false).aiCheck(true).build();
        WorkspaceEntity source = WorkspaceEntity.builder().code("OTHER").name("Новое").nextNumber(1L).isDefault(false)
                .aiExecution(true).build();

        mapper.patchEntityFromEntity(source, target);

        assertEquals("TEAM", target.getCode());
        assertEquals(5L, target.getNextNumber());
        assertEquals("Новое", target.getName());
        assertEquals("Описание", target.getDescription());
        assertEquals(Boolean.TRUE, target.getAiExecution());
        assertEquals(Boolean.TRUE, target.getAiCheck());
        assertEquals(Boolean.TRUE, target.getIsDefault());
        assertFalse(target.getCode().isEmpty());
        assertNull(target.getOwner());
    }
}
