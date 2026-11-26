package com.tgu.tasktracker.dao.converter;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.tgu.tasktracker.dao.model.type.AgentRunStatus;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Конвертеры AgentRunStatus")
class AgentRunStatusConvertersTest {

    private final AgentRunStatusToStringConverter writing = new AgentRunStatusToStringConverter();
    private final StringToAgentRunStatusConverter reading = new StringToAgentRunStatusConverter();

    @Test
    @DisplayName("Каждый статус записывается именем и читается обратно")
    void testRoundTrip() {
        for (AgentRunStatus status : AgentRunStatus.values()) {
            assertEquals(status.name(), writing.convert(status));
            assertEquals(status, reading.convert(status.name()));
        }
    }

    @Test
    @DisplayName("Набор статусов: RUNNING, SUCCESS, FAILED, STOPPED")
    void testStatuses() {
        assertEquals("[RUNNING, SUCCESS, FAILED, STOPPED]", java.util.Arrays.toString(AgentRunStatus.values()));
    }
}
