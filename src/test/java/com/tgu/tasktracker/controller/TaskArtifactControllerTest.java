package com.tgu.tasktracker.controller;

import static com.tgu.tasktracker.TestHelper.NOW;
import static com.tgu.tasktracker.TestHelper.TASK_ID;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Map;
import java.util.UUID;

import com.tgu.tasktracker.config.ReactiveContextFilter;
import com.tgu.tasktracker.config.properties.AppProperties;
import com.tgu.tasktracker.dao.model.entity.TaskArtifactEntity;
import com.tgu.tasktracker.dao.model.type.TaskArtifactType;
import com.tgu.tasktracker.exception.NotFoundException;
import com.tgu.tasktracker.exception.ValidationException;
import com.tgu.tasktracker.exception.handler.GlobalExceptionHandler;
import com.tgu.tasktracker.mapper.entity.TaskArtifactEntityMapperImpl;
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

@WebFluxTest(TaskArtifactController.class)
@ContextConfiguration(classes = {TaskArtifactController.class, TaskArtifactEntityMapperImpl.class, AppProperties.class,
        GlobalExceptionHandler.class, ReactiveContextFilter.class})
@DisplayName("Класс TaskArtifactController")
class TaskArtifactControllerTest {

    private static final UUID ARTIFACT_ID = UUID.fromString("33333333-3333-3333-3333-333333333333");
    private static final String URL = "/api/v1/task/" + TASK_ID + "/artifact";

    @Autowired
    private WebTestClient client;

    @MockitoBean
    private TaskBoardService boardService;

    private TaskArtifactEntity file() {
        TaskArtifactEntity artifact = TaskArtifactEntity.builder().taskId(TASK_ID).type(TaskArtifactType.FILE)
                .name("отчёт.docx").contentType("application/vnd.openxmlformats-officedocument.wordprocessingml.document")
                .size(3L).data(new byte[]{1, 2, 3}).build();
        artifact.setId(ARTIFACT_ID);
        artifact.setCreateTime(NOW);
        return artifact;
    }

    private TaskArtifactEntity link() {
        TaskArtifactEntity artifact = TaskArtifactEntity.builder().taskId(TASK_ID).type(TaskArtifactType.LINK)
                .name("Пример").url("https://example.com/").build();
        artifact.setId(ARTIFACT_ID);
        artifact.setCreateTime(NOW);
        return artifact;
    }

    private MultipartBodyBuilder multipart(String name, byte[] data) {
        MultipartBodyBuilder builder = new MultipartBodyBuilder();
        builder.part("file", new ByteArrayResource(data) {
            @Override
            public String getFilename() {
                return name;
            }
        }).contentType(MediaType.APPLICATION_OCTET_STREAM);
        return builder;
    }

    @Nested
    @DisplayName("POST файл")
    class Upload {

        @Test
        void testOk() {
            when(boardService.addFileArtifact(eq(TASK_ID), eq("report.docx"), any(), any())).thenReturn(Mono.just(file()));

            client.post().uri(URL).body(BodyInserters.fromMultipartData(multipart("report.docx", new byte[]{1, 2, 3}).build()))
                    .exchange()
                    .expectStatus().isCreated()
                    .expectBody()
                    .jsonPath("$.type").isEqualTo("FILE")
                    .jsonPath("$.url").isEqualTo(URL + "/" + ARTIFACT_ID + "/download")
                    .jsonPath("$.data").doesNotExist();
        }

        @Test
        @DisplayName("Недопустимый файл -> 422")
        void testInvalid() {
            when(boardService.addFileArtifact(eq(TASK_ID), eq("run.exe"), any(), any())).thenReturn(Mono.error(
                    new ValidationException("ext", "Неподдерживаемый тип файла")));

            client.post().uri(URL).body(BodyInserters.fromMultipartData(multipart("run.exe", new byte[]{1}).build()))
                    .exchange().expectStatus().isEqualTo(422);
        }

        @Test
        @DisplayName("Файл больше лимита -> 422 без вызова сервиса")
        void testTooLarge() {
            client.post().uri(URL)
                    .body(BodyInserters.fromMultipartData(multipart("big.txt", new byte[10 * 1024 * 1024 + 10]).build()))
                    .exchange()
                    .expectStatus().isEqualTo(422)
                    .expectBody().jsonPath("$.message").isEqualTo("Размер файла превышает допустимый");
        }
    }

    @Nested
    @DisplayName("POST ссылка")
    class Link {

        @Test
        void testOk() {
            when(boardService.addLinkArtifact(TASK_ID, "https://example.com/", "Пример")).thenReturn(Mono.just(link()));

            client.post().uri(URL + "/link").bodyValue(Map.of("url", "https://example.com/", "name", "Пример")).exchange()
                    .expectStatus().isCreated()
                    .expectBody().jsonPath("$.type").isEqualTo("LINK").jsonPath("$.url").isEqualTo("https://example.com/");
        }

        @Test
        @DisplayName("Недопустимый адрес -> 422")
        void testInvalid() {
            when(boardService.addLinkArtifact(eq(TASK_ID), eq("javascript:x"), any())).thenReturn(Mono.error(
                    new ValidationException("scheme", "Допустимы только ссылки http и https")));

            client.post().uri(URL + "/link").bodyValue(Map.of("url", "javascript:x")).exchange()
                    .expectStatus().isEqualTo(422)
                    .expectBody().jsonPath("$.message").isEqualTo("Допустимы только ссылки http и https");
        }
    }

    @Nested
    @DisplayName("GET скачивание")
    class Download {

        @Test
        void testOk() {
            when(boardService.getFileArtifact(TASK_ID, ARTIFACT_ID)).thenReturn(Mono.just(file()));

            client.get().uri(URL + "/" + ARTIFACT_ID + "/download").exchange()
                    .expectStatus().isOk()
                    .expectHeader().value("Content-Disposition", v -> {
                        if (!v.startsWith("attachment")) {
                            throw new AssertionError("Ожидался attachment: " + v);
                        }
                    })
                    .expectHeader().valueEquals("X-Content-Type-Options", "nosniff")
                    .expectBody(byte[].class).isEqualTo(new byte[]{1, 2, 3});
        }

        @Test
        @DisplayName("Неизвестный артефакт -> 404")
        void testNotFound() {
            when(boardService.getFileArtifact(TASK_ID, ARTIFACT_ID)).thenReturn(Mono.error(
                    new NotFoundException("Artifact not found", "Вложение не найдено")));

            client.get().uri(URL + "/" + ARTIFACT_ID + "/download").exchange().expectStatus().isNotFound();
        }
    }

    @Nested
    @DisplayName("GET просмотр")
    class View {

        @Test
        void testOk() {
            TaskArtifactEntity pdf = file();
            pdf.setName("doc.pdf");
            when(boardService.getViewableArtifact(TASK_ID, ARTIFACT_ID)).thenReturn(Mono.just(pdf));

            client.get().uri(URL + "/" + ARTIFACT_ID + "/view").exchange()
                    .expectStatus().isOk()
                    .expectHeader().value("Content-Disposition", v -> {
                        if (!v.startsWith("inline")) {
                            throw new AssertionError("Ожидался inline: " + v);
                        }
                    })
                    .expectHeader().contentType("application/pdf")
                    .expectHeader().valueEquals("X-Content-Type-Options", "nosniff")
                    .expectBody(byte[].class).isEqualTo(new byte[]{1, 2, 3});
        }

        @Test
        @DisplayName("Текст отдаётся как text/plain с CSP sandbox")
        void testText() {
            TaskArtifactEntity txt = file();
            txt.setName("a.json");
            when(boardService.getViewableArtifact(TASK_ID, ARTIFACT_ID)).thenReturn(Mono.just(txt));

            client.get().uri(URL + "/" + ARTIFACT_ID + "/view").exchange()
                    .expectStatus().isOk()
                    .expectHeader().value("Content-Type", v -> {
                        if (!v.startsWith("text/plain")) {
                            throw new AssertionError("Ожидался text/plain: " + v);
                        }
                    })
                    .expectHeader().value("Content-Security-Policy", v -> {
                        if (!v.contains("sandbox")) {
                            throw new AssertionError("Ожидался sandbox: " + v);
                        }
                    });
        }

        @Test
        @DisplayName("Файл, который нельзя открыть -> 422")
        void testNotViewable() {
            when(boardService.getViewableArtifact(TASK_ID, ARTIFACT_ID)).thenReturn(Mono.error(
                    new ValidationException("not viewable", "Этот тип файла нельзя открыть для просмотра, скачайте его")));

            client.get().uri(URL + "/" + ARTIFACT_ID + "/view").exchange().expectStatus().isEqualTo(422);
        }
    }

    @Nested
    @DisplayName("DELETE")
    class Delete {

        @Test
        void testOk() {
            when(boardService.deleteArtifact(TASK_ID, ARTIFACT_ID)).thenReturn(Mono.empty());

            client.delete().uri(URL + "/" + ARTIFACT_ID).exchange().expectStatus().isNoContent();

            verify(boardService).deleteArtifact(TASK_ID, ARTIFACT_ID);
        }

        @Test
        @DisplayName("Неизвестный артефакт -> 404")
        void testNotFound() {
            when(boardService.deleteArtifact(TASK_ID, ARTIFACT_ID)).thenReturn(Mono.error(
                    new NotFoundException("Artifact not found", "Вложение не найдено")));

            client.delete().uri(URL + "/" + ARTIFACT_ID).exchange().expectStatus().isNotFound();
        }
    }
}
