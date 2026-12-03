package com.tgu.tasktracker.controller;

import static com.tgu.tasktracker.TestHelper.QUESTION_ID;
import static com.tgu.tasktracker.TestHelper.TASK_ID;
import static com.tgu.tasktracker.TestHelper.createTestQuestion;
import static com.tgu.tasktracker.TestHelper.createTestTask;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import com.tgu.tasktracker.config.ReactiveContextFilter;
import com.tgu.tasktracker.dao.model.type.TaskStatus;
import com.tgu.tasktracker.exception.NotFoundException;
import com.tgu.tasktracker.exception.ValidationException;
import com.tgu.tasktracker.exception.handler.GlobalExceptionHandler;
import com.tgu.tasktracker.mapper.entity.TaskEntityMapperImpl;
import com.tgu.tasktracker.mapper.entity.TaskArtifactEntityMapperImpl;
import com.tgu.tasktracker.mapper.entity.TaskCommentEntityMapperImpl;
import com.tgu.tasktracker.mapper.entity.TaskQuestionEntityMapperImpl;
import com.tgu.tasktracker.mapper.function.TaskResultMapper;
import com.tgu.tasktracker.service.ActorType;
import com.tgu.tasktracker.service.TaskBoardService;
import com.tgu.tasktracker.service.TaskDetails;
import com.tgu.tasktracker.service.TaskSummary;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.WebFluxTest;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@WebFluxTest(TaskController.class)
@ContextConfiguration(classes = {TaskController.class, TaskEntityMapperImpl.class, TaskQuestionEntityMapperImpl.class, TaskCommentEntityMapperImpl.class, TaskArtifactEntityMapperImpl.class,
        TaskResultMapper.class, GlobalExceptionHandler.class, ReactiveContextFilter.class})
@DisplayName("Класс TaskController")
class TaskControllerTest {

    private static final String URL = "/api/v1/task";

    @Autowired
    private WebTestClient client;

    @MockitoBean
    private TaskBoardService boardService;

    @Nested
    @DisplayName("POST /api/v1/task")
    class Create {

        @Test
        void testOk() {
            when(boardService.createTask(any(), any())).thenReturn(Mono.just(createTestTask(TaskStatus.BACKLOG)));

            client.post().uri(URL).bodyValue(Map.of("title", "Подготовить отчёт")).exchange()
                    .expectStatus().isCreated()
                    .expectBody()
                    .jsonPath("$.id").isEqualTo(TASK_ID.toString())
                    .jsonPath("$.status").isEqualTo("BACKLOG")
                    .jsonPath("$.iconType").isEqualTo("DEFAULT")
                    .jsonPath("$.key").isEqualTo("TEAM-1")
                    .jsonPath("$.workspaceCode").isEqualTo("TEAM")
                    .jsonPath("$.number").isEqualTo(1);
        }

        @Test
        @DisplayName("Пустой заголовок -> 422 с сообщением на русском")
        void testBlankTitle() {
            when(boardService.createTask(any(), any())).thenReturn(Mono.error(
                    new ValidationException("Task title is required", "Заголовок задачи обязателен")));

            client.post().uri(URL).bodyValue(Map.of("title", "")).exchange()
                    .expectStatus().isEqualTo(422)
                    .expectBody().jsonPath("$.message").isEqualTo("Заголовок задачи обязателен");
        }

        @Test
        @DisplayName("Неизвестный статус -> 400")
        void testBadStatus() {
            client.post().uri(URL).bodyValue(Map.of("title", "x", "status", "WRONG")).exchange()
                    .expectStatus().isBadRequest();
        }
    }

    @Nested
    @DisplayName("GET /api/v1/task")
    class FindAll {

        @Test
        void testOk() {
            when(boardService.listTasks(null)).thenReturn(
                    Flux.just(new TaskSummary(createTestTask(TaskStatus.REVISION), 2, 1)));

            client.get().uri(URL).exchange()
                    .expectStatus().isOk()
                    .expectBody()
                    .jsonPath("$[0].status").isEqualTo("REVISION")
                    .jsonPath("$[0].questionsCount").isEqualTo(2)
                    .jsonPath("$[0].unansweredQuestionsCount").isEqualTo(1);
        }

        @Test
        @DisplayName("Фильтр по статусу")
        void testFilter() {
            when(boardService.listTasks(TaskStatus.DONE)).thenReturn(Flux.empty());

            client.get().uri(URL + "?status=DONE").exchange().expectStatus().isOk();

            verify(boardService).listTasks(TaskStatus.DONE);
        }

        @Test
        @DisplayName("Неизвестный статус фильтра -> 400")
        void testBadFilter() {
            client.get().uri(URL + "?status=WRONG").exchange().expectStatus().isBadRequest();
        }
    }

    @Nested
    @DisplayName("GET /api/v1/task/{id}")
    class FindById {

        @Test
        void testOk() {
            when(boardService.getTask(TASK_ID)).thenReturn(Mono.just(
                    new TaskDetails(createTestTask(TaskStatus.BACKLOG), List.of(createTestQuestion(null)))));

            client.get().uri(URL + "/" + TASK_ID).exchange()
                    .expectStatus().isOk()
                    .expectBody()
                    .jsonPath("$.questions[0].id").isEqualTo(QUESTION_ID.toString())
                    .jsonPath("$.unansweredQuestionsCount").isEqualTo(1);
        }

        @Test
        @DisplayName("Неизвестная задача -> 404")
        void testNotFound() {
            when(boardService.getTask(TASK_ID)).thenReturn(Mono.error(
                    new NotFoundException("Task not found", "Задача не найдена")));

            client.get().uri(URL + "/" + TASK_ID).exchange()
                    .expectStatus().isNotFound()
                    .expectBody().jsonPath("$.message").isEqualTo("Задача не найдена");
        }

        @Test
        @DisplayName("Некорректный идентификатор -> 400")
        void testBadId() {
            client.get().uri(URL + "/not-uuid").exchange().expectStatus().isBadRequest();
        }
    }

    @Nested
    @DisplayName("PUT /api/v1/task/{id}")
    class Update {

        @Test
        void testOk() {
            when(boardService.updateTask(eq(TASK_ID), any())).thenReturn(Mono.just(createTestTask(TaskStatus.IN_PROGRESS)));

            client.put().uri(URL + "/" + TASK_ID)
                    .bodyValue(Map.of("title", "Новое", "description", "Описание", "dueDate", "2026-11-01T00:00:00Z"))
                    .exchange()
                    .expectStatus().isOk()
                    .expectBody().jsonPath("$.status").isEqualTo("IN_PROGRESS");
        }

        @Test
        @DisplayName("Неизвестная задача -> 404")
        void testNotFound() {
            when(boardService.updateTask(eq(TASK_ID), any())).thenReturn(Mono.error(
                    new NotFoundException("Task not found", "Задача не найдена")));

            client.put().uri(URL + "/" + TASK_ID).bodyValue(Map.of("title", "Новое")).exchange()
                    .expectStatus().isNotFound();
        }
    }

    @Nested
    @DisplayName("PATCH /api/v1/task/{id}/status")
    class ChangeStatus {

        @Test
        void testOk() {
            when(boardService.changeStatus(TASK_ID, TaskStatus.CHECKING, ActorType.HUMAN))
                    .thenReturn(Mono.just(createTestTask(TaskStatus.CHECKING)));

            client.patch().uri(URL + "/" + TASK_ID + "/status").bodyValue(Map.of("status", "CHECKING")).exchange()
                    .expectStatus().isOk()
                    .expectBody().jsonPath("$.status").isEqualTo("CHECKING");
        }

        @Test
        @DisplayName("Неизвестный статус -> 400")
        void testBadStatus() {
            client.patch().uri(URL + "/" + TASK_ID + "/status").bodyValue(Map.of("status", "WRONG")).exchange()
                    .expectStatus().isBadRequest();
        }

        @Test
        @DisplayName("Неизвестная задача -> 404")
        void testNotFound() {
            when(boardService.changeStatus(TASK_ID, TaskStatus.DONE, ActorType.HUMAN)).thenReturn(Mono.error(
                    new NotFoundException("Task not found", "Задача не найдена")));

            client.patch().uri(URL + "/" + TASK_ID + "/status").bodyValue(Map.of("status", "DONE")).exchange()
                    .expectStatus().isNotFound();
        }
    }

    @Nested
    @DisplayName("DELETE /api/v1/task/{id}")
    class Delete {

        @Test
        void testOk() {
            when(boardService.deleteTask(TASK_ID)).thenReturn(Mono.empty());

            client.delete().uri(URL + "/" + TASK_ID).exchange().expectStatus().isNoContent();

            verify(boardService).deleteTask(TASK_ID);
        }

        @Test
        @DisplayName("Неизвестная задача -> 404")
        void testNotFound() {
            when(boardService.deleteTask(TASK_ID)).thenReturn(Mono.error(
                    new NotFoundException("Task not found", "Задача не найдена")));

            client.delete().uri(URL + "/" + TASK_ID).exchange().expectStatus().isNotFound();
        }
    }
}
