package com.tgu.tasktracker.controller;

import static com.tgu.tasktracker.TestHelper.QUESTION_ID;
import static com.tgu.tasktracker.TestHelper.TASK_ID;
import static com.tgu.tasktracker.TestHelper.createTestQuestion;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Map;

import com.tgu.tasktracker.config.ReactiveContextFilter;
import com.tgu.tasktracker.exception.NotFoundException;
import com.tgu.tasktracker.exception.ValidationException;
import com.tgu.tasktracker.exception.handler.GlobalExceptionHandler;
import com.tgu.tasktracker.mapper.entity.TaskQuestionEntityMapperImpl;
import com.tgu.tasktracker.service.TaskBoardService;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.WebFluxTest;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;

import reactor.core.publisher.Mono;

@WebFluxTest(TaskQuestionController.class)
@ContextConfiguration(classes = {TaskQuestionController.class, TaskQuestionEntityMapperImpl.class,
        GlobalExceptionHandler.class, ReactiveContextFilter.class})
@DisplayName("Класс TaskQuestionController")
class TaskQuestionControllerTest {

    private static final String URL = "/api/v1/task/" + TASK_ID + "/question";

    @Autowired
    private WebTestClient client;

    @MockitoBean
    private TaskBoardService boardService;

    @Nested
    @DisplayName("POST вопрос")
    class Add {

        @Test
        void testOk() {
            when(boardService.addQuestion(any(), any())).thenReturn(Mono.just(createTestQuestion(null)));

            client.post().uri(URL).bodyValue(Map.of("text", "Какой формат нужен?")).exchange()
                    .expectStatus().isCreated()
                    .expectBody()
                    .jsonPath("$.id").isEqualTo(QUESTION_ID.toString())
                    .jsonPath("$.text").isEqualTo("Какой формат нужен?")
                    .jsonPath("$.answer").doesNotExist();
        }

        @Test
        @DisplayName("Неизвестная задача -> 404")
        void testNotFound() {
            when(boardService.addQuestion(any(), any())).thenReturn(Mono.error(
                    new NotFoundException("Task not found", "Задача не найдена")));

            client.post().uri(URL).bodyValue(Map.of("text", "?")).exchange().expectStatus().isNotFound();
        }

        @Test
        @DisplayName("Пустой текст -> 422")
        void testBlank() {
            when(boardService.addQuestion(any(), any())).thenReturn(Mono.error(
                    new ValidationException("blank", "Текст не может быть пустым")));

            client.post().uri(URL).bodyValue(Map.of("text", "")).exchange().expectStatus().isEqualTo(422);
        }
    }

    @Nested
    @DisplayName("DELETE вопрос")
    class DeleteQuestion {

        @Test
        void testOk() {
            when(boardService.deleteQuestion(TASK_ID, QUESTION_ID)).thenReturn(Mono.empty());

            client.delete().uri(URL + "/" + QUESTION_ID).exchange().expectStatus().isNoContent();

            verify(boardService).deleteQuestion(TASK_ID, QUESTION_ID);
        }

        @Test
        @DisplayName("Неизвестный вопрос -> 404")
        void testNotFound() {
            when(boardService.deleteQuestion(TASK_ID, QUESTION_ID)).thenReturn(Mono.error(
                    new NotFoundException("Question not found", "Вопрос не найден")));

            client.delete().uri(URL + "/" + QUESTION_ID).exchange()
                    .expectStatus().isNotFound()
                    .expectBody().jsonPath("$.message").isEqualTo("Вопрос не найден");
        }
    }

    @Nested
    @DisplayName("Ответ")
    class Answer {

        @Test
        void testSet() {
            when(boardService.setAnswer(TASK_ID, QUESTION_ID, "PDF")).thenReturn(Mono.just(createTestQuestion("PDF")));

            client.put().uri(URL + "/" + QUESTION_ID + "/answer").bodyValue(Map.of("answer", "PDF")).exchange()
                    .expectStatus().isOk()
                    .expectBody().jsonPath("$.answer").isEqualTo("PDF");
        }

        @Test
        @DisplayName("Пустой ответ -> 422")
        void testBlank() {
            when(boardService.setAnswer(TASK_ID, QUESTION_ID, "")).thenReturn(Mono.error(
                    new ValidationException("blank", "Текст не может быть пустым")));

            client.put().uri(URL + "/" + QUESTION_ID + "/answer").bodyValue(Map.of("answer", "")).exchange()
                    .expectStatus().isEqualTo(422);
        }

        @Test
        void testDelete() {
            when(boardService.deleteAnswer(TASK_ID, QUESTION_ID)).thenReturn(Mono.just(createTestQuestion(null)));

            client.delete().uri(URL + "/" + QUESTION_ID + "/answer").exchange()
                    .expectStatus().isOk()
                    .expectBody().jsonPath("$.answer").doesNotExist().jsonPath("$.text").exists();
        }

        @Test
        @DisplayName("Удаление ответа неизвестного вопроса -> 404")
        void testDeleteNotFound() {
            when(boardService.deleteAnswer(TASK_ID, QUESTION_ID)).thenReturn(Mono.error(
                    new NotFoundException("Question not found", "Вопрос не найден")));

            client.delete().uri(URL + "/" + QUESTION_ID + "/answer").exchange().expectStatus().isNotFound();
        }
    }
}
