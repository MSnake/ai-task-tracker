package com.tgu.tasktracker.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import com.tgu.tasktracker.config.ReactiveContextFilter;
import com.tgu.tasktracker.dao.model.entity.WorkspaceEntity;
import com.tgu.tasktracker.exception.ImpossibleOperationException;
import com.tgu.tasktracker.exception.NotFoundException;
import com.tgu.tasktracker.exception.ValidationException;
import com.tgu.tasktracker.exception.handler.GlobalExceptionHandler;
import com.tgu.tasktracker.mapper.entity.WorkspaceEntityMapperImpl;
import com.tgu.tasktracker.service.entity.WorkspaceEntityService;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.WebFluxTest;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@WebFluxTest(WorkspaceController.class)
@ContextConfiguration(classes = {WorkspaceController.class, WorkspaceEntityMapperImpl.class, GlobalExceptionHandler.class,
        ReactiveContextFilter.class})
@DisplayName("Класс WorkspaceController")
class WorkspaceControllerTest {

    private static final String URL = "/api/v1/workspace";
    private static final UUID ID = UUID.fromString("22222222-2222-2222-2222-222222222222");

    @Autowired
    private WebTestClient client;

    @MockitoBean
    private WorkspaceEntityService service;

    private WorkspaceEntity workspace() {
        return WorkspaceEntity.builder().id(ID).code("TEAM").name("Команда разработки").description("Основной продукт")
                .aiExecution(true).aiCheck(true).isDefault(false).nextNumber(9L).tasksCount(8L)
                .createTime(Instant.parse("2026-11-27T10:00:00Z")).lastModifyTime(Instant.parse("2026-11-27T10:00:00Z")).build();
    }

    @Nested
    @DisplayName("POST /api/v1/workspace")
    class Create {

        @Test
        @DisplayName("Создаёт область и возвращает 201 с кодом, без счётчика номеров")
        void testOk() {
            when(service.createWorkspace(any())).thenReturn(Mono.just(workspace()));

            client.post().uri(URL).bodyValue(Map.of("code", "TEAM", "name", "Команда разработки")).exchange()
                    .expectStatus().isCreated()
                    .expectBody()
                    .jsonPath("$.id").isEqualTo(ID.toString())
                    .jsonPath("$.code").isEqualTo("TEAM")
                    .jsonPath("$.isDefault").isEqualTo(false)
                    .jsonPath("$.aiExecution").isEqualTo(true)
                    .jsonPath("$.aiCheck").isEqualTo(true)
                    .jsonPath("$.tasksCount").isEqualTo(8)
                    .jsonPath("$.nextNumber").doesNotExist();
        }

        @Test
        @DisplayName("Неверный код -> 422 с сообщением на русском")
        void testInvalidCode() {
            when(service.createWorkspace(any())).thenReturn(Mono.error(
                    new ValidationException("Workspace code is invalid: 1ABC", "Код области: заглавные латинские буквы")));

            client.post().uri(URL).bodyValue(Map.of("code", "1ABC", "name", "x")).exchange()
                    .expectStatus().isEqualTo(422)
                    .expectBody().jsonPath("$.message").isEqualTo("Код области: заглавные латинские буквы");
        }

        @Test
        @DisplayName("Дубликат кода -> 409")
        void testDuplicate() {
            when(service.createWorkspace(any())).thenReturn(Mono.error(
                    new ImpossibleOperationException("Workspace code already exists: TEAM", "Область уже существует")));

            client.post().uri(URL).bodyValue(Map.of("code", "TEAM", "name", "x")).exchange().expectStatus().isEqualTo(409);
        }
    }

    @Nested
    @DisplayName("GET /api/v1/workspace")
    class Find {

        @Test
        @DisplayName("Список областей с числом задач")
        void testList() {
            when(service.findAllWithTaskCount()).thenReturn(Flux.just(workspace()));

            client.get().uri(URL).exchange().expectStatus().isOk()
                    .expectBody().jsonPath("$[0].code").isEqualTo("TEAM").jsonPath("$[0].tasksCount").isEqualTo(8);
        }

        @Test
        @DisplayName("Неизвестная область -> 404")
        void testNotFound() {
            when(service.getById(ID)).thenReturn(Mono.error(new NotFoundException("Workspace not found", "Область не найдена")));

            client.get().uri(URL + "/" + ID).exchange().expectStatus().isNotFound();
        }
    }

    @Nested
    @DisplayName("PUT /api/v1/workspace/{id}")
    class Update {

        @Test
        @DisplayName("Код из запроса в сервис не передаётся")
        void testCodeIgnored() {
            when(service.updateWorkspace(eq(ID), any())).thenReturn(Mono.just(workspace()));

            client.put().uri(URL + "/" + ID).bodyValue(Map.of("code", "HACK", "name", "Новое", "isDefault", true))
                    .exchange().expectStatus().isOk();

            ArgumentCaptor<WorkspaceEntity> captor = ArgumentCaptor.forClass(WorkspaceEntity.class);
            verify(service).updateWorkspace(eq(ID), captor.capture());
            assertNull(captor.getValue().getCode());
            assertEquals("Новое", captor.getValue().getName());
            assertEquals(Boolean.TRUE, captor.getValue().getIsDefault());
        }
    }

    @Nested
    @DisplayName("DELETE /api/v1/workspace/{id}")
    class Delete {

        @Test
        @DisplayName("Пустая область удаляется -> 204")
        void testOk() {
            when(service.deleteWorkspace(ID)).thenReturn(Mono.empty());

            client.delete().uri(URL + "/" + ID).exchange().expectStatus().isNoContent();
        }

        @Test
        @DisplayName("Область с задачами -> 409")
        void testHasTasks() {
            when(service.deleteWorkspace(ID)).thenReturn(Mono.error(
                    new ImpossibleOperationException("Workspace has tasks", "Нельзя удалить область, в которой есть задачи")));

            client.delete().uri(URL + "/" + ID).exchange().expectStatus().isEqualTo(409)
                    .expectBody().jsonPath("$.message").isEqualTo("Нельзя удалить область, в которой есть задачи");
        }
    }
}
