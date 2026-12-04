package com.tgu.tasktracker;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayName("Шаблон агента agent-template")
class AgentTemplateTest {

    private static final Path TEMPLATE = Path.of("agent-template");
    private static final Path SKILLS = TEMPLATE.resolve("skills");
    private static final Pattern INDEX_LINE = Pattern.compile("^- \\[`([^`]+)`]\\(([^)]+)\\) — (.+)$", Pattern.MULTILINE);
    private static final List<String> KINDS = List.of("code", "research", "docs", "data-analysis", "general");

    private static String read(Path file) throws IOException {
        return Files.readString(file, StandardCharsets.UTF_8);
    }

    private static Set<String> indexedPaths() throws IOException {
        Set<String> result = new TreeSet<>();
        Matcher matcher = INDEX_LINE.matcher(read(SKILLS.resolve("INDEX.md")));
        while (matcher.find()) {
            result.add(matcher.group(2));
        }
        return result;
    }

    private static Set<String> skillFiles() throws IOException {
        Set<String> result = new TreeSet<>();
        for (String role : List.of("executor", "reviewer")) {
            try (Stream<Path> files = Files.list(SKILLS.resolve(role))) {
                files.filter(file -> file.toString().endsWith(".md"))
                        .forEach(file -> result.add(role + "/" + file.getFileName()));
            }
        }
        return result;
    }

    @Nested
    @DisplayName("Каталог навыков")
    class Index {

        @Test
        @DisplayName("Каждый навык из INDEX.md существует")
        void testEveryIndexedSkillFileExists() throws IOException {
            for (String path : indexedPaths()) {
                assertTrue(Files.isRegularFile(SKILLS.resolve(path)), "нет файла навыка: " + path);
            }
        }

        @Test
        @DisplayName("Каждый файл навыка перечислен в INDEX.md")
        void testEverySkillFileIsIndexed() throws IOException {
            assertEquals(skillFiles(), indexedPaths());
        }

        @Test
        @DisplayName("Для обеих ролей есть пять навыков, включая запасной general")
        void testAllKindsExistForBothRoles() throws IOException {
            Set<String> expected = new TreeSet<>();
            for (String role : List.of("executor", "reviewer")) {
                KINDS.forEach(kind -> expected.add(role + "/" + kind + ".md"));
            }
            assertEquals(expected, indexedPaths());
        }
    }

    @Nested
    @DisplayName("Содержимое навыков")
    class Content {

        @Test
        @DisplayName("У каждого навыка есть раздел «Когда применять» и заголовок")
        void testSkillsHaveWhenToApplySection() throws IOException {
            for (String path : skillFiles()) {
                String text = read(SKILLS.resolve(path));
                assertTrue(text.startsWith("# "), path + ": нет заголовка");
                assertTrue(text.contains("## Когда применять"), path + ": нет раздела «Когда применять»");
            }
        }

        @Test
        @DisplayName("Навыки исполнителя: порядок работы, критерий готовности, set_solution и строка «Применены навыки»")
        void testExecutorSkillsStructure() throws IOException {
            for (String kind : KINDS) {
                String path = "executor/" + kind + ".md";
                String text = read(SKILLS.resolve(path));
                for (String section : List.of("## Порядок работы", "## Готово, когда", "## Что приложить")) {
                    assertTrue(text.contains(section), path + ": нет раздела " + section);
                }
                assertTrue(text.contains("set_solution"), path + ": нет set_solution");
                assertTrue(text.contains("Применены навыки"), path + ": нет строки «Применены навыки»");
            }
        }

        @Test
        @DisplayName("Навыки ревьюера: чек-лист, критерий замечаний, вердикт через submit_review и запрет правок")
        void testReviewerSkillsForbidEditingAndMentionSubmitReview() throws IOException {
            for (String kind : KINDS) {
                String path = "reviewer/" + kind + ".md";
                String text = read(SKILLS.resolve(path));
                for (String section : List.of("## Чек-лист проверки", "## Замечание, если", "## Вердикт")) {
                    assertTrue(text.contains(section), path + ": нет раздела " + section);
                }
                assertTrue(text.contains("submit_review"), path + ": нет submit_review");
                assertTrue(text.toLowerCase().contains("не правь"), path + ": нет запрета правок");
                assertFalse(text.contains("set_solution(") || text.contains("add_artifact("),
                        path + ": ревьюер не должен писать решение и вложения");
            }
        }

        @Test
        @DisplayName("AGENTS.md ссылается на каталог навыков и описывает обе роли")
        void testAgentsMdMentionsIndexAndBothRoles() throws IOException {
            String text = read(TEMPLATE.resolve("AGENTS.md"));

            assertTrue(text.contains("skills/INDEX.md"));
            assertTrue(text.contains("skills/executor/"));
            assertTrue(text.contains("skills/reviewer/"));
            assertTrue(text.contains("AI-Reviewer"));
            assertTrue(text.contains("submit_review"));
        }
    }
}
