package com.tgu.tasktracker.mapper.entity;

import static com.tgu.tasktracker.TestHelper.INSTANCE_ID;
import static com.tgu.tasktracker.TestHelper.NOW;
import static com.tgu.tasktracker.TestHelper.RUN_ID;
import static com.tgu.tasktracker.TestHelper.TASK_ID;
import static com.tgu.tasktracker.TestHelper.createTestRun;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.tgu.tasktracker.dao.model.entity.AgentRunEntity;
import com.tgu.tasktracker.dao.model.type.AgentRunKind;
import com.tgu.tasktracker.dao.model.type.AgentRunStatus;
import com.tgu.tasktracker.model.response.AgentRunResponseDto;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

@DisplayName("Класс AgentRunEntityMapper")
class AgentRunEntityMapperTest {

    private final AgentRunEntityMapper mapper = Mappers.getMapper(AgentRunEntityMapper.class);

    @Test
    @DisplayName("Entity отображается в Response DTO со всеми полями")
    void testEntityToResponseDto() {
        AgentRunEntity run = createTestRun(AgentRunStatus.FAILED, false);
        run.setExitCode(3);
        run.setFinishedAt(NOW.plusSeconds(60));
        run.setError("ошибка");

        AgentRunResponseDto dto = mapper.entityToResponseDto(run);

        assertEquals(RUN_ID, dto.getId());
        assertEquals(TASK_ID, dto.getTaskId());
        assertNull(dto.getTaskTitle());
        assertEquals("pi", dto.getAgentId());
        assertEquals("anthropic/claude-sonnet", dto.getModel());
        assertEquals(4242L, dto.getPid());
        assertEquals(AgentRunStatus.FAILED, dto.getStatus());
        assertFalse(dto.getActive());
        assertFalse(dto.getStopRequested());
        assertEquals(3, dto.getExitCode());
        assertEquals(AgentRunKind.WORK, dto.getKind());
        assertNull(dto.getReviewApproved());
        assertEquals(NOW, dto.getStartedAt());
        assertEquals(NOW.plusSeconds(60), dto.getFinishedAt());
        assertEquals("ошибка", dto.getError());
        assertEquals(run.getLogFile(), dto.getLogFile());
        assertEquals(INSTANCE_ID, dto.getInstanceId());
    }

    @Test
    @DisplayName("patchEntityFromEntity не меняет id, createTime и createUser")
    void testPatchKeepsIdentity() {
        AgentRunEntity target = createTestRun(AgentRunStatus.RUNNING, true);
        target.setCreateUser("alice");
        AgentRunEntity source = createTestRun(AgentRunStatus.STOPPED, false);
        source.setId(java.util.UUID.randomUUID());
        source.setCreateUser("bob");
        source.setCreateTime(NOW.plusSeconds(5));

        mapper.patchEntityFromEntity(source, target);

        assertEquals(RUN_ID, target.getId());
        assertEquals("alice", target.getCreateUser());
        assertEquals(NOW, target.getCreateTime());
        assertEquals(AgentRunStatus.STOPPED, target.getStatus());
        assertTrue(!target.getActive());
    }
}
