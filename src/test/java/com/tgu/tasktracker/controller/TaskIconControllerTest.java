package com.tgu.tasktracker.controller;

import static com.tgu.tasktracker.TestHelper.TASK_ID;
import static com.tgu.tasktracker.TestHelper.createTestTask;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Map;

import com.tgu.tasktracker.config.ReactiveContextFilter;
import com.tgu.tasktracker.config.properties.AppProperties;
import com.tgu.tasktracker.dao.model.entity.TaskEntity;
import com.tgu.tasktracker.dao.model.type.TaskIconType;
import com.tgu.tasktracker.dao.model.type.TaskStatus;
import com.tgu.tasktracker.exception.ValidationException;
import com.tgu.tasktracker.exception.handler.GlobalExceptionHandler;
import com.tgu.tasktracker.mapper.entity.TaskEntityMapperImpl;
import com.tgu.tasktracker.service.TaskBoardService;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.WebFluxTest;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.http.client.MultipartBodyBuilder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.reactive.function.BodyInserters;

import reactor.core.publisher.Mono;

@WebFluxTest(TaskIconController.class)
@ContextConfiguration(classes = {TaskIconController.class, TaskEntityMapperImpl.class, AppProperties.class,
        GlobalExceptionHandler.class, ReactiveContextFilter.class})
@DisplayName("Класс TaskIconController")
class TaskIconControllerTest {

    private static final String URL = "/api/v1/task/" + TASK_ID + "/icon";

    @Autowired
    private WebTestClient client;

    @MockitoBean
    private TaskBoardService boardService;

    private TaskEntity imageTask() {
        TaskEntity task = createTestTask(TaskStatus.BACKLOG);
        task.setIconType(TaskIconType.IMAGE);
        task.setIconContentType("image/png");
        task.setIconData(new byte[]{1, 2, 3});
        return task;
    }

    private MultipartBodyBuilder file(String contentType, byte[] data) {
        MultipartBodyBuilder builder = new MultipartBodyBuilder();
        builder.part("file", new ByteArrayResource(data) {
            @Override
            public String getFilename() {
                return "icon";
            }
        }).contentType(MediaType.parseMediaType(contentType));
        return builder;
    }

    @Nested
    @DisplayName("PUT картинка")
    class Upload {

        @Test
        void testOk() {
            when(boardService.setImageIcon(eq(TASK_ID), eq("image/png"), any())).thenReturn(Mono.just(imageTask()));

            client.put().uri(URL).body(BodyInserters.fromMultipartData(file("image/png", new byte[]{1, 2, 3}).build()))
                    .exchange()
                    .expectStatus().isOk()
                    .expectBody()
                    .jsonPath("$.iconType").isEqualTo("IMAGE")
                    .jsonPath("$.iconUrl").value(url -> org.junit.jupiter.api.Assertions.assertTrue(
                            ((String) url).startsWith("/api/v1/task/" + TASK_ID + "/icon")));
        }

        @Test
        @DisplayName("Неподдерживаемый тип -> 422")
        void testUnsupported() {
            when(boardService.setImageIcon(eq(TASK_ID), eq("text/plain"), any())).thenReturn(Mono.error(
                    new ValidationException("Unsupported", "Неподдерживаемый тип файла. Допустимы png, jpg, webp и svg")));

            client.put().uri(URL).body(BodyInserters.fromMultipartData(file("text/plain", new byte[]{1}).build()))
                    .exchange()
                    .expectStatus().isEqualTo(422)
                    .expectBody().jsonPath("$.message").isEqualTo("Неподдерживаемый тип файла. Допустимы png, jpg, webp и svg");
        }

        @Test
        @DisplayName("Файл больше 1 МБ -> 422, сервис не вызывается")
        void testTooLarge() {
            client.put().uri(URL)
                    .body(BodyInserters.fromMultipartData(file("image/png", new byte[1024 * 1024 + 10]).build()))
                    .exchange()
                    .expectStatus().isEqualTo(422)
                    .expectBody().jsonPath("$.message").isEqualTo("Размер файла превышает допустимый");
        }
    }

    @Nested
    @DisplayName("PUT эмодзи")
    class Emoji {

        @Test
        void testOk() {
            TaskEntity task = createTestTask(TaskStatus.BACKLOG);
            task.setIconType(TaskIconType.EMOJI);
            task.setIconEmoji("🚀");
            when(boardService.setEmojiIcon(TASK_ID, "🚀")).thenReturn(Mono.just(task));

            client.put().uri(URL).bodyValue(Map.of("emoji", "🚀")).exchange()
                    .expectStatus().isOk()
                    .expectBody().jsonPath("$.iconType").isEqualTo("EMOJI").jsonPath("$.iconEmoji").isEqualTo("🚀");
        }
    }

    @Nested
    @DisplayName("GET иконка")
    class Get {

        @Test
        void testOk() {
            when(boardService.getIcon(TASK_ID)).thenReturn(Mono.just(imageTask()));

            client.get().uri(URL).exchange()
                    .expectStatus().isOk()
                    .expectHeader().contentType(MediaType.IMAGE_PNG)
                    .expectHeader().valueEquals("X-Content-Type-Options", "nosniff")
                    .expectBody(byte[].class).isEqualTo(new byte[]{1, 2, 3});
        }

        @Test
        @DisplayName("Без загруженной картинки -> 404")
        void testNoImage() {
            when(boardService.getIcon(TASK_ID)).thenReturn(Mono.just(createTestTask(TaskStatus.BACKLOG)));

            client.get().uri(URL).exchange().expectStatus().isNotFound();
        }
    }

    @Nested
    @DisplayName("DELETE иконка")
    class Reset {

        @Test
        void testOk() {
            when(boardService.resetIcon(TASK_ID)).thenReturn(Mono.just(createTestTask(TaskStatus.BACKLOG)));

            client.delete().uri(URL).exchange()
                    .expectStatus().isOk()
                    .expectBody().jsonPath("$.iconType").isEqualTo("DEFAULT");

            verify(boardService).resetIcon(TASK_ID);
        }
    }
}
