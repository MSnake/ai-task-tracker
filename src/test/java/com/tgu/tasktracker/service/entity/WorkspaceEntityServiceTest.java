package com.tgu.tasktracker.service.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.UUID;

import com.tgu.tasktracker.dao.model.entity.WorkspaceEntity;
import com.tgu.tasktracker.dao.repository.WorkspaceR2dbcRepository;
import com.tgu.tasktracker.exception.ImpossibleOperationException;
import com.tgu.tasktracker.exception.NotFoundException;
import com.tgu.tasktracker.exception.ValidationException;
import com.tgu.tasktracker.utils.validator.WorkspaceValidator;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.dao.DataIntegrityViolationException;

import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@DisplayName("Класс WorkspaceEntityService")
class WorkspaceEntityServiceTest {

    private static final UUID ID = UUID.fromString("11111111-1111-1111-1111-111111111111");

    private final WorkspaceR2dbcRepository repository = mock(WorkspaceR2dbcRepository.class);
    private final WorkspaceEntityService service = new WorkspaceEntityService(repository, new WorkspaceValidator());

    private WorkspaceEntity stored(boolean isDefault) {
        return WorkspaceEntity.builder().id(ID).code("TEAM").name("Команда").aiExecution(true).isDefault(isDefault)
                .nextNumber(5L).build();
    }

    private void echoSave() {
        when(repository.save(any(WorkspaceEntity.class)))
                .thenAnswer(invocation -> Mono.just(invocation.getArgument(0)));
    }

    @Nested
    @DisplayName("Создание области")
    class Create {

        @Test
        @DisplayName("Приводит код к верхнему регистру, ставит счётчик 1 и не делает область по умолчанию")
        void testOk() {
            when(repository.existsByCode("TEAM")).thenReturn(Mono.just(false));
            echoSave();
            WorkspaceEntity input = WorkspaceEntity.builder().code(" team ").name("Команда").isDefault(true)
                    .nextNumber(99L).build();

            StepVerifier.create(service.createWorkspace(input))
                    .assertNext(saved -> {
                        assertEquals("TEAM", saved.getCode());
                        assertEquals(1L, saved.getNextNumber());
                        assertFalse(saved.getIsDefault());
                        assertTrue(saved.getAiExecution());
                        assertFalse(saved.getAiCheck());
                    })
                    .verifyComplete();
        }

        @Test
        @DisplayName("Дубликат кода — ImpossibleOperationException")
        void testDuplicate() {
            when(repository.existsByCode("TEAM")).thenReturn(Mono.just(true));
            WorkspaceEntity input = WorkspaceEntity.builder().code("TEAM").name("Команда").build();

            StepVerifier.create(service.createWorkspace(input)).expectError(ImpossibleOperationException.class).verify();
            verify(repository, never()).save(any(WorkspaceEntity.class));
        }

        @Test
        @DisplayName("Нарушение уникальности в БД превращается в ImpossibleOperationException")
        void testDuplicateInDb() {
            when(repository.existsByCode("TEAM")).thenReturn(Mono.just(false));
            when(repository.save(any(WorkspaceEntity.class)))
                    .thenReturn(Mono.error(new DataIntegrityViolationException("uq_workspace_code")));

            StepVerifier.create(service.createWorkspace(WorkspaceEntity.builder().code("TEAM").name("Команда").build()))
                    .expectError(ImpossibleOperationException.class).verify();
        }

        @Test
        @DisplayName("Неверный код — ValidationException")
        void testInvalidCode() {
            StepVerifier.create(service.createWorkspace(WorkspaceEntity.builder().code("1ABC").name("Команда").build()))
                    .expectError(ValidationException.class).verify();
        }
    }

    @Nested
    @DisplayName("Изменение области")
    class Update {

        @Test
        @DisplayName("Меняет название, описание, Manual и владельца, но не код и не счётчик")
        void testOk() {
            when(repository.findWithTaskCountById(ID)).thenReturn(Mono.just(stored(true)));
            echoSave();
            WorkspaceEntity source = WorkspaceEntity.builder().code("OTHER").name("Новое").description("Описание")
                    .aiExecution(true).aiCheck(true).owner("owner").nextNumber(1L).build();

            StepVerifier.create(service.updateWorkspace(ID, source))
                    .assertNext(saved -> {
                        assertEquals("TEAM", saved.getCode());
                        assertEquals(5L, saved.getNextNumber());
                        assertEquals("Новое", saved.getName());
                        assertEquals("Описание", saved.getDescription());
                        assertTrue(saved.getAiExecution());
                        assertTrue(saved.getAiCheck());
                    })
                    .verifyComplete();
        }

        @Test
        @DisplayName("Назначение области по умолчанию сначала снимает флаг у прежней, затем сохраняет")
        void testSwitchDefault() {
            when(repository.findWithTaskCountById(ID)).thenReturn(Mono.just(stored(false)));
            when(repository.clearDefault()).thenReturn(Mono.just(1));
            echoSave();

            StepVerifier.create(service.updateWorkspace(ID, WorkspaceEntity.builder().isDefault(true).build()))
                    .assertNext(saved -> assertTrue(saved.getIsDefault()))
                    .verifyComplete();

            InOrder order = inOrder(repository);
            order.verify(repository).clearDefault();
            ArgumentCaptor<WorkspaceEntity> captor = ArgumentCaptor.forClass(WorkspaceEntity.class);
            order.verify(repository).save(captor.capture());
            assertTrue(captor.getValue().getIsDefault());
        }

        @Test
        @DisplayName("Снять флаг у текущей области по умолчанию нельзя")
        void testUnsetDefault() {
            when(repository.findWithTaskCountById(ID)).thenReturn(Mono.just(stored(true)));

            StepVerifier.create(service.updateWorkspace(ID, WorkspaceEntity.builder().isDefault(false).build()))
                    .expectError(ImpossibleOperationException.class).verify();
            verify(repository, never()).save(any(WorkspaceEntity.class));
        }

        @Test
        @DisplayName("Неизвестная область — NotFoundException")
        void testNotFound() {
            when(repository.findWithTaskCountById(ID)).thenReturn(Mono.empty());

            StepVerifier.create(service.updateWorkspace(ID, WorkspaceEntity.builder().name("x").build()))
                    .expectError(NotFoundException.class).verify();
        }
    }

    @Nested
    @DisplayName("Удаление области")
    class Delete {

        @Test
        @DisplayName("Удаляет пустую область, не являющуюся областью по умолчанию")
        void testOk() {
            when(repository.findWithTaskCountById(ID)).thenReturn(Mono.just(stored(false)));
            when(repository.countTasks(ID)).thenReturn(Mono.just(0L));
            when(repository.deleteById(ID)).thenReturn(Mono.empty());

            StepVerifier.create(service.deleteWorkspace(ID)).verifyComplete();
            verify(repository).deleteById(ID);
        }

        @Test
        @DisplayName("Область с задачами не удаляется")
        void testHasTasks() {
            when(repository.findWithTaskCountById(ID)).thenReturn(Mono.just(stored(false)));
            when(repository.countTasks(ID)).thenReturn(Mono.just(2L));

            StepVerifier.create(service.deleteWorkspace(ID)).expectError(ImpossibleOperationException.class).verify();
            verify(repository, never()).deleteById(any(UUID.class));
        }

        @Test
        @DisplayName("Область по умолчанию не удаляется")
        void testDefault() {
            when(repository.findWithTaskCountById(ID)).thenReturn(Mono.just(stored(true)));
            when(repository.countTasks(ID)).thenReturn(Mono.just(0L));

            StepVerifier.create(service.deleteWorkspace(ID)).expectError(ImpossibleOperationException.class).verify();
            verify(repository, never()).deleteById(any(UUID.class));
        }
    }

    @Nested
    @DisplayName("Выдача номера задачи")
    class AllocateNumber {

        @Test
        @DisplayName("Делегирует репозиторию атомарную выдачу номера")
        void testOk() {
            when(repository.allocateNumber(ID)).thenReturn(Mono.just(5L));

            StepVerifier.create(service.allocateNumber(ID)).expectNext(5L).verifyComplete();
        }

        @Test
        @DisplayName("Неизвестная область — NotFoundException")
        void testNotFound() {
            when(repository.allocateNumber(ID)).thenReturn(Mono.empty());

            StepVerifier.create(service.allocateNumber(ID)).expectError(NotFoundException.class).verify();
        }
    }

    @Nested
    @DisplayName("Поиск по коду")
    class GetByCode {

        @Test
        @DisplayName("Код приводится к верхнему регистру")
        void testOk() {
            when(repository.findByCode("TEAM")).thenReturn(Mono.just(stored(false)));

            StepVerifier.create(service.getByCode("team")).expectNextCount(1).verifyComplete();
        }

        @Test
        @DisplayName("Неизвестный код — NotFoundException")
        void testNotFound() {
            when(repository.findByCode("NOPE")).thenReturn(Mono.empty());

            StepVerifier.create(service.getByCode("NOPE")).expectError(NotFoundException.class).verify();
        }
    }
}
