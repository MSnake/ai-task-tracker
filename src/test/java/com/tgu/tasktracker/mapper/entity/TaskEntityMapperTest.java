package com.tgu.tasktracker.mapper.entity;

import static com.tgu.tasktracker.TestHelper.WORKSPACE_ID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.UUID;

import com.tgu.tasktracker.dao.model.entity.TaskEntity;
import com.tgu.tasktracker.model.request.TaskRequestDto;
import com.tgu.tasktracker.model.response.TaskResponseDto;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Класс TaskEntityMapper")
class TaskEntityMapperTest {

    private final TaskEntityMapper mapper = new TaskEntityMapperImpl();

    @Test
    @DisplayName("Ответ содержит область, номер и ключ задачи")
    void testResponseKey() {
        TaskEntity task = TaskEntity.builder().title("Задача").workspaceId(WORKSPACE_ID).workspaceCode("TEAM")
                .number(12L).createdByAgent(true).build();

        TaskResponseDto dto = mapper.entityToResponseDto(task);

        assertEquals("TEAM-12", dto.getKey());
        assertEquals("TEAM", dto.getWorkspaceCode());
        assertEquals(12L, dto.getNumber());
        assertEquals(WORKSPACE_ID, dto.getWorkspaceId());
        assertEquals(Boolean.TRUE, dto.getCreatedByAgent());
    }

    @Test
    @DisplayName("Без кода области или номера ключа нет")
    void testNoKey() {
        assertNull(mapper.entityToResponseDto(TaskEntity.builder().title("Задача").build()).getKey());
        assertNull(mapper.entityToResponseDto(TaskEntity.builder().title("Задача").workspaceCode("TEAM").build()).getKey());
    }

    @Test
    @DisplayName("Запрос переносит область и оставляет Manual пустым для наследования")
    void testRequestToEntity() {
        TaskRequestDto dto = new TaskRequestDto();
        dto.setTitle("Задача");
        dto.setWorkspaceId(WORKSPACE_ID);

        TaskEntity entity = mapper.requestDtoToEntity(dto);

        assertEquals(WORKSPACE_ID, entity.getWorkspaceId());
        assertNull(entity.getAiExecution());
    }

    @Test
    @DisplayName("aiExecution и aiCheck переходят из запроса в сущность и из сущности в ответ; патч не затирает их пустым значением")
    void testAiFlagsMapping() {
        TaskRequestDto dto = new TaskRequestDto();
        dto.setTitle("Задача");
        dto.setAiExecution(true);
        dto.setAiCheck(true);

        TaskEntity entity = mapper.requestDtoToEntity(dto);
        assertEquals(Boolean.TRUE, entity.getAiExecution());
        assertEquals(Boolean.TRUE, entity.getAiCheck());
        assertEquals(Boolean.TRUE, mapper.entityToResponseDto(entity).getAiCheck());

        TaskEntity target = TaskEntity.builder().title("Старое").aiExecution(true).aiCheck(true).build();
        mapper.patchEntityFromEntity(TaskEntity.builder().title("Новое").build(), target);
        assertEquals(Boolean.TRUE, target.getAiExecution());
        assertEquals(Boolean.TRUE, target.getAiCheck());
    }

    @Test
    @DisplayName("Патч не меняет область, номер, признак создания агентом и код области")
    void testPatchKeepsKey() {
        TaskEntity target = TaskEntity.builder().title("Старое").workspaceId(WORKSPACE_ID).workspaceCode("TEAM").number(3L)
                .createdByAgent(false).build();
        TaskEntity source = TaskEntity.builder().title("Новое").workspaceId(UUID.randomUUID()).workspaceCode("OTHER")
                .number(99L).createdByAgent(true).build();

        mapper.patchEntityFromEntity(source, target);

        assertEquals("Новое", target.getTitle());
        assertEquals(WORKSPACE_ID, target.getWorkspaceId());
        assertEquals("TEAM", target.getWorkspaceCode());
        assertEquals(3L, target.getNumber());
        assertEquals(Boolean.FALSE, target.getCreatedByAgent());
    }
}
