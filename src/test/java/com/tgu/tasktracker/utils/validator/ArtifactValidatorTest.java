package com.tgu.tasktracker.utils.validator;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.tgu.tasktracker.config.properties.AppProperties;
import com.tgu.tasktracker.exception.ValidationException;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayName("Класс ArtifactValidator")
class ArtifactValidatorTest {

    private final ArtifactValidator validator = new ArtifactValidator(new AppProperties());

    @Nested
    @DisplayName("Файл")
    class File {

        @Test
        void testOk() {
            for (String name : new String[]{"a.docx", "b.TXT", "c.json", "d.jpg", "e.PNG", "f.md", "g.pdf"}) {
                assertDoesNotThrow(() -> validator.validateFile(name, new byte[]{1}), name);
            }
        }

        @Test
        @DisplayName("Недопустимое расширение")
        void testExtension() {
            ValidationException e = assertThrows(ValidationException.class,
                    () -> validator.validateFile("run.exe", new byte[]{1}));
            assertEquals(true, e.getUserMessage().startsWith("Неподдерживаемый тип файла"));
            assertThrows(ValidationException.class, () -> validator.validateFile("noext", new byte[]{1}));
            assertThrows(ValidationException.class, () -> validator.validateFile("page.html", new byte[]{1}));
        }

        @Test
        @DisplayName("Пустой файл и файл больше лимита")
        void testSize() {
            assertThrows(ValidationException.class, () -> validator.validateFile("a.txt", new byte[0]));
            ValidationException e = assertThrows(ValidationException.class,
                    () -> validator.validateFile("a.txt", new byte[10 * 1024 * 1024 + 1]));
            assertEquals("Размер файла превышает 10 МБ", e.getUserMessage());
        }

        @Test
        @DisplayName("Нет имени")
        void testNoName() {
            assertThrows(ValidationException.class, () -> validator.validateFile(" ", new byte[]{1}));
        }
    }

    @Nested
    @DisplayName("Ссылка")
    class Link {

        @Test
        void testOk() {
            assertDoesNotThrow(() -> validator.validateLink("https://example.com/a?b=1", null));
            assertDoesNotThrow(() -> validator.validateLink("http://localhost:8080/x", "Локально"));
        }

        @Test
        @DisplayName("Опасные и некорректные адреса")
        void testInvalid() {
            for (String url : new String[]{"javascript:alert(1)", "ftp://host/file", "file:///etc/passwd",
                    "data:text/html,x", "example.com", "/relative", "http://", "", "  ", "ht tp://x"}) {
                assertThrows(ValidationException.class, () -> validator.validateLink(url, null), url);
            }
        }
        }

    @Nested
    @DisplayName("Просмотр в браузере")
    class View {

        @Test
        void testViewable() {
            assertEquals("image/png", ArtifactValidator.viewContentType("a.PNG"));
            assertEquals("application/pdf", ArtifactValidator.viewContentType("a.pdf"));
            assertEquals("text/plain; charset=utf-8", ArtifactValidator.viewContentType("a.md"));
            assertEquals("text/plain; charset=utf-8", ArtifactValidator.viewContentType("a.json"));
        }

        @Test
        @DisplayName("docx, xlsx, svg и файлы без расширения открыть нельзя")
        void testNotViewable() {
            for (String name : new String[]{"a.docx", "a.xlsx", "a.svg", "a.html", "noext"}) {
                assertEquals(null, ArtifactValidator.viewContentType(name), name);
            }
        }
    }
}
