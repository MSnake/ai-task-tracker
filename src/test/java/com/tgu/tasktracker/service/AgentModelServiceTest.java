package com.tgu.tasktracker.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import com.tgu.tasktracker.config.properties.AppProperties;
import com.tgu.tasktracker.exception.NotFoundException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@DisplayName("Класс AgentModelService")
class AgentModelServiceTest {

    private static final String PI_TABLE = """
            provider    model                         context  max-out  thinking  images
            openrouter  ~anthropic/claude-sonnet-latest  1M       128K     yes       yes
            openrouter  anthropic/claude-sonnet-5.5    1M       128K     yes       yes
            openai      gpt-4o-mini                    128K     16K      no        yes
            """;

    @TempDir
    Path dir;

    private final AppProperties properties = new AppProperties();
    private final AgentLaunchService launchService = mock(AgentLaunchService.class);
    private final AgentProcessStarter starter = mock(AgentProcessStarter.class);
    private AppProperties.Profile pi;
    private AppProperties.Profile opencode;
    private AgentModelService service;

    @BeforeEach
    void setUp() {
        pi = new AppProperties.Profile("pi", "pi", List.of("pi", "-p", "{prompt}"));
        pi.setModelsCommand(List.of("pi", "--list-models"));
        pi.setModelsFormat(AppProperties.ModelsFormat.TABLE);
        opencode = new AppProperties.Profile("opencode", "OpenCode", List.of("opencode", "run", "{prompt}"));
        opencode.setModelsCommand(List.of("opencode", "models"));
        when(launchService.listAvailable()).thenReturn(Mono.just(List.of(pi, opencode)));
        service = new AgentModelService(properties, launchService, starter);
    }

    @Nested
    @DisplayName("Разбор вывода команды")
    class Parse {

        @Test
        @DisplayName("Таблица: провайдер и модель собираются в provider/model, заголовок пропускается")
        void testTable() {
            assertEquals(List.of("openrouter/~anthropic/claude-sonnet-latest", "openrouter/anthropic/claude-sonnet-5.5",
                            "openai/gpt-4o-mini"),
                    AgentModelService.parseModels(PI_TABLE, AppProperties.ModelsFormat.TABLE));
        }

        @Test
        @DisplayName("Строки: пустые строки, цветовые коды, дубликаты и мусор отбрасываются")
        void testLines() {
            String output = "\u001B[0mopencode/big-pickle\n\nopencode/flint-40b-free\nopencode/big-pickle\n"
                    + "Error: something went wrong\n--help\n";

            assertEquals(List.of("opencode/big-pickle", "opencode/flint-40b-free"),
                    AgentModelService.parseModels(output, AppProperties.ModelsFormat.LINES));
        }

        @Test
        @DisplayName("Пустой вывод -> пустой список")
        void testEmpty() {
            assertEquals(List.of(), AgentModelService.parseModels("", AppProperties.ModelsFormat.TABLE));
            assertEquals(List.of(), AgentModelService.parseModels("  \n", AppProperties.ModelsFormat.LINES));
        }
    }

    @Nested
    @DisplayName("Список моделей агента")
    class Models {

        @Test
        @DisplayName("Модели берутся из команды агента и кэшируются")
        void testCached() throws IOException {
            when(starter.capture(any(), any())).thenReturn(PI_TABLE);

            StepVerifier.create(service.getModels("pi"))
                    .expectNextMatches(m -> m.models().size() == 3 && m.defaultModel() == null)
                    .verifyComplete();
            StepVerifier.create(service.getModels("pi")).expectNextCount(1).verifyComplete();

            verify(starter, times(1)).capture(any(), any());
        }

        @Test
        @DisplayName("Просроченный кэш обновляется")
        void testCacheExpired() throws IOException {
            properties.getAgent().setModelsCacheTtl(Duration.ZERO);
            when(starter.capture(any(), any())).thenReturn(PI_TABLE);

            StepVerifier.create(service.getModels("pi")).expectNextCount(1).verifyComplete();
            StepVerifier.create(service.getModels("pi")).expectNextCount(1).verifyComplete();

            verify(starter, times(2)).capture(any(), any());
        }

        @Test
        @DisplayName("Ошибка команды -> список из конфигурации, результат не кэшируется")
        void testCommandFailure() throws IOException {
            pi.setModels(List.of("static/model"));
            when(starter.capture(any(), any())).thenThrow(new IOException("not found"));

            StepVerifier.create(service.getModels("pi"))
                    .expectNextMatches(m -> m.models().equals(List.of("static/model")))
                    .verifyComplete();
            StepVerifier.create(service.getModels("pi")).expectNextCount(1).verifyComplete();

            verify(starter, times(2)).capture(any(), any());
        }

        @Test
        @DisplayName("Без команды список берётся из конфигурации, невалидные значения отбрасываются")
        void testStaticModels() {
            opencode.setModelsCommand(List.of());
            opencode.setModels(List.of("sonnet", "opus", "bad model", "--flag"));

            StepVerifier.create(service.getModels("opencode"))
                    .expectNextMatches(m -> m.models().equals(List.of("sonnet", "opus")))
                    .verifyComplete();
        }

        @Test
        @DisplayName("Агент не установлен -> NotFoundException")
        void testUnknownAgent() {
            StepVerifier.create(service.getModels("claude")).expectError(NotFoundException.class).verify();
        }
    }

    @Nested
    @DisplayName("Модель агента по умолчанию")
    class DefaultModel {

        @Test
        @DisplayName("Читается из JSON-файла настроек агента: провайдер и модель собираются через /")
        void testFromFile() throws IOException {
            Path settings = Files.writeString(dir.resolve("settings.json"),
                    "{\"defaultProvider\":\"openrouter\",\"defaultModel\":\"anthropic/claude-sonnet-5.5\"}");
            pi.setDefaultModelFile(settings.toString());
            pi.setDefaultModelFields(List.of("defaultProvider", "defaultModel"));
            when(starter.capture(any(), any())).thenReturn(PI_TABLE);

            StepVerifier.create(service.getModels("pi"))
                    .expectNextMatches(m -> "openrouter/anthropic/claude-sonnet-5.5".equals(m.defaultModel())
                            && m.models().size() == 3)
                    .verifyComplete();
        }

        @Test
        @DisplayName("Файл с комментариями (jsonc) читается")
        void testJsonWithComments() throws IOException {
            Path settings = Files.writeString(dir.resolve("opencode.jsonc"),
                    "{\n  // модель по умолчанию\n  \"model\": \"opencode/big-pickle\",\n}");
            opencode.setDefaultModelFile(settings.toString());
            opencode.setDefaultModelFields(List.of("model"));
            try {
                when(starter.capture(any(), any())).thenReturn("opencode/big-pickle\nopencode/flint-40b-free\n");
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }

            StepVerifier.create(service.getModels("opencode"))
                    .expectNextMatches(m -> "opencode/big-pickle".equals(m.defaultModel()))
                    .verifyComplete();
        }

        @Test
        @DisplayName("Явная модель в конфигурации приоритетнее файла; если её нет в списке, она добавляется первой")
        void testExplicitDefaultAddedToList() throws IOException {
            pi.setDefaultModel("custom/model");
            pi.setDefaultModelFile(dir.resolve("none.json").toString());
            pi.setDefaultModelFields(List.of("model"));
            when(starter.capture(any(), any())).thenReturn(PI_TABLE);

            StepVerifier.create(service.getModels("pi"))
                    .expectNextMatches(m -> "custom/model".equals(m.defaultModel())
                            && "custom/model".equals(m.models().get(0)) && m.models().size() == 4)
                    .verifyComplete();
        }

        @Test
        @DisplayName("Нет файла, нет поля или битый JSON -> модель по умолчанию не определена")
        void testUnresolved() throws IOException {
            when(starter.capture(any(), any())).thenReturn(PI_TABLE);
            pi.setDefaultModelFields(List.of("defaultModel"));

            pi.setDefaultModelFile(dir.resolve("missing.json").toString());
            StepVerifier.create(service.getModels("pi")).expectNextMatches(m -> m.defaultModel() == null).verifyComplete();

            pi.setDefaultModelFile(Files.writeString(dir.resolve("empty.json"), "{}").toString());
            StepVerifier.create(service.getModels("pi")).expectNextMatches(m -> m.defaultModel() == null).verifyComplete();

            pi.setDefaultModelFile(Files.writeString(dir.resolve("broken.json"), "{not json").toString());
            StepVerifier.create(service.getModels("pi")).expectNextMatches(m -> m.defaultModel() == null).verifyComplete();
        }

        @Test
        @DisplayName("Модель по умолчанию с недопустимыми символами игнорируется")
        void testInvalidDefault() throws IOException {
            pi.setDefaultModel("--yolo");
            when(starter.capture(any(), any())).thenReturn(PI_TABLE);

            StepVerifier.create(service.getModels("pi")).expectNextMatches(m -> m.defaultModel() == null).verifyComplete();
        }
    }
}
