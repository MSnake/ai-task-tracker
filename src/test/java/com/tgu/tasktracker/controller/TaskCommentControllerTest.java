package com.tgu.tasktracker.controller;

import static com.tgu.tasktracker.TestHelper.COMMENT_ID;
import static com.tgu.tasktracker.TestHelper.TASK_ID;
import static com.tgu.tasktracker.TestHelper.createTestComment;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Map;

import com.tgu.tasktracker.config.ReactiveContextFilter;
import com.tgu.tasktracker.dao.model.type.TaskCommentKind;
import com.tgu.tasktracker.exception.ImpossibleOperationException;
import com.tgu.tasktracker.exception.ValidationException;
import com.tgu.tasktracker.exception.handler.GlobalExceptionHandler;
import com.tgu.tasktracker.mapper.entity.TaskCommentEntityMapperImpl;
import com.tgu.tasktracker.service.TaskBoardService;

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

@WebFluxTest(TaskCommentController.class)
@ContextConfiguration(classes = {TaskCommentController.class, TaskCommentEntityMapperImpl.class,
        GlobalExceptionHandler.class, ReactiveContextFilter.class})
@DisplayName("Класс TaskCommentController")
class TaskCommentControllerTest {

    private static final String URL = "/api/v1/task/" + TASK_ID + "/comment";

    @Autowired
    private WebTestClient client;

    @MockitoBean
    private TaskBoardService boardService;

    @Nested
    @DisplayName("GET комментарии")
    class ListComments {

        @Test
        void testOk() {
            when(boardService.listComments(TASK_ID)).thenReturn(Flux.just(
                    createTestComment(TaskCommentKind.COMMENT), createTestComment(TaskCommentKind.REVIEW_REJECTED)));

            client.get().uri(URL).exchange().expectStatus().isOk()
                    .expectBody()
                    .jsonPath("$[0].authorType").isEqualTo("HUMAN")
                    .jsonPath("$[0].kind").isEqualTo("COMMENT")
                    .jsonPath("$[1].authorType").isEqualTo("AI_REVIEWER")
                    .jsonPath("$[1].kind").isEqualTo("REVIEW_REJECTED");
        }
    }

    @Nested
    @DisplayName("POST комментарий")
    class Add {

        @Test
        void testOk() {
            when(boardService.addComment(eq(TASK_ID), any())).thenReturn(Mono.just(createTestComment(TaskCommentKind.COMMENT)));

            client.post().uri(URL).bodyValue(Map.of("text", "Нужно поправить README")).exchange()
                    .expectStatus().isCreated()
                    .expectBody()
                    .jsonPath("$.id").isEqualTo(COMMENT_ID.toString())
                    .jsonPath("$.authorType").isEqualTo("HUMAN")
                    .jsonPath("$.text").isEqualTo("Нужно поправить README");
            verify(boardService).addComment(TASK_ID, "Нужно поправить README");
        }

        @Test
        @DisplayName("Пустой текст -> 422")
        void testBlank() {
            when(boardService.addComment(eq(TASK_ID), any())).thenReturn(Mono.error(
                    new ValidationException("blank", "Текст не может быть пустым")));

            client.post().uri(URL).bodyValue(Map.of("text", " ")).exchange().expectStatus().isEqualTo(422);
        }
    }

    @Nested
    @DisplayName("DELETE комментарий")
    class Delete {

        @Test
        void testOk() {
            when(boardService.deleteComment(TASK_ID, COMMENT_ID)).thenReturn(Mono.empty());

            client.delete().uri(URL + "/" + COMMENT_ID).exchange().expectStatus().isNoContent();
        }

        @Test
        @DisplayName("Вердикт AI-Reviewer удалить нельзя -> 409")
        void testVerdictConflict() {
            when(boardService.deleteComment(TASK_ID, COMMENT_ID)).thenReturn(Mono.error(
                    new ImpossibleOperationException("verdict", "Вердикт AI-Reviewer удалить нельзя")));

            client.delete().uri(URL + "/" + COMMENT_ID).exchange().expectStatus().isEqualTo(409);
        }
    }
}
