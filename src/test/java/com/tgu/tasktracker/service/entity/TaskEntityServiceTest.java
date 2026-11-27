package com.tgu.tasktracker.service.entity;

import static com.tgu.tasktracker.TestHelper.TASK_ID;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;

import com.tgu.tasktracker.dao.repository.TaskR2dbcRepository;
import com.tgu.tasktracker.exception.NotFoundException;
import com.tgu.tasktracker.exception.ValidationException;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@DisplayName("Класс TaskEntityService")
class TaskEntityServiceTest {

    private final TaskR2dbcRepository repository = mock(TaskR2dbcRepository.class);
    private final TaskEntityService service = new TaskEntityService(repository);

    @Nested
    @DisplayName("Разбор идентификатора или ключа задачи")
    class ResolveId {

        @Test
        @DisplayName("UUID возвращается как есть, без обращения к БД")
        void testUuid() {
            StepVerifier.create(service.resolveId(" " + TASK_ID + " ")).expectNext(TASK_ID).verifyComplete();

            verify(repository, never()).findIdByKey(anyString(), anyLong());
        }

        @Test
        @DisplayName("Ключ ищется по коду области и номеру, регистр кода не важен")
        void testKey() {
            when(repository.findIdByKey("TEAM", 1L)).thenReturn(Mono.just(TASK_ID));

            StepVerifier.create(service.resolveId("team-1")).expectNext(TASK_ID).verifyComplete();
        }

        @Test
        @DisplayName("Неизвестный ключ — NotFoundException")
        void testUnknownKey() {
            when(repository.findIdByKey("TEAM", 99L)).thenReturn(Mono.empty());

            StepVerifier.create(service.resolveId("TEAM-99")).expectError(NotFoundException.class).verify();
        }

        @Test
        @DisplayName("Неверный формат — ValidationException, БД не вызывается")
        void testInvalid() {
            for (String value : new String[] {"", "abc", "TEAM-", "TEAM-0", "1"}) {
                StepVerifier.create(service.resolveId(value)).expectError(ValidationException.class).verify();
            }
            StepVerifier.create(service.resolveId(null)).expectError(ValidationException.class).verify();

            verify(repository, never()).findIdByKey(any(), anyLong());
        }
    }
}
