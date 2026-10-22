package com.tgu.tasktracker.mcp;

import static com.tgu.tasktracker.TestHelper.QUESTION_ID;
import static com.tgu.tasktracker.TestHelper.TASK_ID;
import static com.tgu.tasktracker.TestHelper.createTestQuestion;
import static com.tgu.tasktracker.TestHelper.createTestTask;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;

import com.tgu.tasktracker.dao.model.entity.TaskEntity;
import com.tgu.tasktracker.dao.model.entity.TaskQuestionEntity;
import com.tgu.tasktracker.dao.model.type.TaskStatus;
import com.tgu.tasktracker.exception.ImpossibleOperationException;
import com.tgu.tasktracker.exception.NotFoundException;
import com.tgu.tasktracker.exception.ValidationException;
import com.tgu.tasktracker.mapper.entity.TaskEntityMapperImpl;
import com.tgu.tasktracker.mapper.entity.TaskQuestionEntityMapperImpl;
import com.tgu.tasktracker.mapper.function.TaskResultMapper;
import com.tgu.tasktracker.model.response.TaskQuestionResponseDto;
import com.tgu.tasktracker.model.response.TaskResponseDto;
import com.tgu.tasktracker.service.TaskBoardService;
import com.tgu.tasktracker.service.TaskDetails;
import com.tgu.tasktracker.service.TaskSummary;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@SpringJUnitConfig(classes = {TaskMcpTools.class, TaskEntityMapperImpl.class, TaskQuestionEntityMapperImpl.class,
        TaskResultMapper.class})
@DisplayName("Класс TaskMcpTools")
class TaskMcpToolsTest {

    private static final String TASK = TASK_ID.toString();
    private static final String QUESTION = QUESTION_ID.toString();

    @Autowired
    private TaskMcpTools tools;

    @org.junit.jupiter.api.BeforeEach
    void allowAgent() {
        when(boardService.getTaskForAgent(any())).thenReturn(Mono.just(createTestTask(TaskStatus.BACKLOG)));
    }

    @MockitoBean
    private TaskBoardService boardService;

    @Nested
    @DisplayName("list_tasks")
    class ListTasks {

        @Test
        void testOk() {
            when(boardService.listTasks(TaskStatus.REVISION))
                    .thenReturn(Flux.just(new TaskSummary(createTestTask(TaskStatus.REVISION), 1, 1)));

            List<TaskResponseDto> result = tools.listTasks("revision");

            assertEquals(1, result.size());
            assertEquals(1L, result.get(0).getUnansweredQuestionsCount());
        }

        @Test
        @DisplayName("Без фильтра")
        void testNoFilter() {
            when(boardService.listTasks(null)).thenReturn(Flux.empty());

            assertEquals(0, tools.listTasks(null).size());
        }

        @Test
        @DisplayName("Неизвестный статус")
        void testBadStatus() {
            assertThrows(ValidationException.class, () -> tools.listTasks("WRONG"));
        }
    }

    @Nested
    @DisplayName("get_task")
    class GetTask {

        @Test
        void testOk() {
            when(boardService.getTask(TASK_ID)).thenReturn(Mono.just(
                    new TaskDetails(createTestTask(TaskStatus.DEVELOP), List.of(createTestQuestion("PDF")))));

            TaskResponseDto dto = tools.getTask(TASK);

            assertEquals(TASK_ID, dto.getId());
            assertEquals("PDF", dto.getQuestions().get(0).getAnswer());
        }

        @Test
        @DisplayName("Неизвестная задача -> ошибка tool")
        void testNotFound() {
            when(boardService.getTask(TASK_ID)).thenReturn(Mono.error(
                    new NotFoundException("Task not found: " + TASK, "Задача не найдена")));

            NotFoundException e = assertThrows(NotFoundException.class, () -> tools.getTask(TASK));
            assertEquals("Task not found: " + TASK, e.getMessage());
        }

        @Test
        @DisplayName("Некорректный UUID")
        void testBadUuid() {
            assertThrows(ValidationException.class, () -> tools.getTask("abc"));
        }
    }

    @Nested
    @DisplayName("create_task / update_task / move_task")
    class Modify {

        @Test
        void testCreate() {
            when(boardService.createTask(any())).thenReturn(Mono.just(createTestTask(TaskStatus.BACKLOG)));

            tools.createTask("Заголовок", "Описание", "2026-11-01");

            ArgumentCaptor<TaskEntity> captor = ArgumentCaptor.forClass(TaskEntity.class);
            verify(boardService).createTask(captor.capture());
            assertEquals("Заголовок", captor.getValue().getTitle());
            assertEquals(Instant.parse("2026-11-01T00:00:00Z"), captor.getValue().getDueDate());
        }

        @Test
        @DisplayName("Создание без дедлайна")
        void testCreateNoDueDate() {
            when(boardService.createTask(any())).thenReturn(Mono.just(createTestTask(TaskStatus.BACKLOG)));

            tools.createTask("Заголовок", null, null);

            ArgumentCaptor<TaskEntity> captor = ArgumentCaptor.forClass(TaskEntity.class);
            verify(boardService).createTask(captor.capture());
            assertNull(captor.getValue().getDueDate());
        }

        @Test
        void testUpdate() {
            when(boardService.patchTask(TASK_ID, "Новое", null, null))
                    .thenReturn(Mono.just(createTestTask(TaskStatus.BACKLOG)));

            assertEquals(TASK_ID, tools.updateTask(TASK, "Новое", null, null).getId());
        }

        @Test
        void testMove() {
            when(boardService.changeStatus(TASK_ID, TaskStatus.REVISION))
                    .thenReturn(Mono.just(createTestTask(TaskStatus.REVISION)));

            assertEquals(TaskStatus.REVISION, tools.moveTask(TASK, "REVISION").getStatus());
        }

        @Test
        @DisplayName("Перемещение неизвестной задачи")
        void testMoveNotFound() {
            when(boardService.changeStatus(eq(TASK_ID), any())).thenReturn(Mono.error(
                    new NotFoundException("Task not found", "Задача не найдена")));

            assertThrows(NotFoundException.class, () -> tools.moveTask(TASK, "DONE"));
        }

        @Test
        @DisplayName("Manual-задачу агент двигать не может")
        void testMoveManual() {
            when(boardService.getTaskForAgent(TASK_ID)).thenReturn(Mono.error(
                    new ImpossibleOperationException("marked Manual", "Задача помечена как Manual")));

            when(boardService.changeStatus(any(), any())).thenReturn(Mono.empty());
            when(boardService.addQuestion(any(), any())).thenReturn(Mono.empty());
            when(boardService.setAnswer(any(), any(), any())).thenReturn(Mono.empty());
            when(boardService.patchTask(any(), any(), any(), any())).thenReturn(Mono.empty());
            assertThrows(ImpossibleOperationException.class, () -> tools.moveTask(TASK, "DEVELOP"));
            assertThrows(ImpossibleOperationException.class, () -> tools.askQuestion(TASK, "?"));
            assertThrows(ImpossibleOperationException.class, () -> tools.recordAnswer(TASK, QUESTION, "A"));
            assertThrows(ImpossibleOperationException.class, () -> tools.updateTask(TASK, "Н", null, null));
        }

        @Test
        @DisplayName("Перемещение в неизвестный статус")
        void testMoveBadStatus() {
            assertThrows(ValidationException.class, () -> tools.moveTask(TASK, "ARCHIVE"));
            verify(boardService, never()).changeStatus(any(), any());
        }
    }

    @Nested
    @DisplayName("Вопросы и ответы")
    class Questions {

        @Test
        @DisplayName("ask_question возвращает questionId")
        void testAsk() {
            when(boardService.addQuestion(eq(TASK_ID), any())).thenReturn(Mono.just(createTestQuestion(null)));

            TaskMcpTools.AskQuestionResult result = tools.askQuestion(TASK, "Какой формат нужен?");

            assertEquals(QUESTION_ID, result.questionId());
            ArgumentCaptor<TaskQuestionEntity> captor = ArgumentCaptor.forClass(TaskQuestionEntity.class);
            verify(boardService).addQuestion(eq(TASK_ID), captor.capture());
            assertEquals("Какой формат нужен?", captor.getValue().getText());
        }

        @Test
        @DisplayName("ask_question: неизвестная задача")
        void testAskNotFound() {
            when(boardService.addQuestion(eq(TASK_ID), any())).thenReturn(Mono.error(
                    new NotFoundException("Task not found", "Задача не найдена")));

            assertThrows(NotFoundException.class, () -> tools.askQuestion(TASK, "?"));
        }

        @Test
        void testRecordAnswer() {
            when(boardService.setAnswer(TASK_ID, QUESTION_ID, "PDF")).thenReturn(Mono.just(createTestQuestion("PDF")));

            assertEquals("PDF", tools.recordAnswer(TASK, QUESTION, "PDF").getAnswer());
        }

        @Test
        @DisplayName("record_answer: неизвестный вопрос")
        void testRecordAnswerNotFound() {
            when(boardService.setAnswer(any(), any(), any())).thenReturn(Mono.error(
                    new NotFoundException("Question not found", "Вопрос не найден")));

            assertThrows(NotFoundException.class, () -> tools.recordAnswer(TASK, QUESTION, "PDF"));
        }

        @Test
        @DisplayName("wait_for_answer: ответ получен")
        void testWaitAnswered() {
            when(boardService.awaitAnswer(eq(TASK_ID), eq(QUESTION_ID), any()))
                    .thenReturn(Mono.just(createTestQuestion("PDF")));

            TaskMcpTools.WaitAnswerResult result = tools.waitForAnswer(TASK, QUESTION, 5);

            assertEquals(true, result.answered());
            assertEquals("PDF", result.question().getAnswer());
        }

        @Test
        @DisplayName("wait_for_answer: ответа нет")
        void testWaitTimeout() {
            when(boardService.awaitAnswer(eq(TASK_ID), eq(QUESTION_ID), any())).thenReturn(Mono.empty());

            TaskMcpTools.WaitAnswerResult result = tools.waitForAnswer(TASK, QUESTION, null);

            assertEquals(false, result.answered());
            assertNull(result.question());
        }

        @Test
        void testUnanswered() {
            when(boardService.getUnansweredQuestions(TASK_ID)).thenReturn(Flux.just(createTestQuestion(null)));

            List<TaskQuestionResponseDto> result = tools.getUnansweredQuestions(TASK);

            assertEquals(1, result.size());
            assertNull(result.get(0).getAnswer());
        }
    }
}
