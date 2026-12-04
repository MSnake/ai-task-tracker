package com.tgu.tasktracker.service;

import static com.tgu.tasktracker.TestHelper.COMMENT_ID;
import static com.tgu.tasktracker.TestHelper.QUESTION_ID;
import static com.tgu.tasktracker.TestHelper.TASK_ID;
import static com.tgu.tasktracker.TestHelper.WORKSPACE_ID;
import static com.tgu.tasktracker.TestHelper.createTestWorkspace;
import static com.tgu.tasktracker.TestHelper.RUN_ID;
import static com.tgu.tasktracker.TestHelper.createTestComment;
import static com.tgu.tasktracker.TestHelper.createTestRun;
import static com.tgu.tasktracker.TestHelper.createTestQuestion;
import static com.tgu.tasktracker.TestHelper.createTestTask;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.tgu.tasktracker.config.properties.AppProperties;
import com.tgu.tasktracker.dao.model.entity.TaskArtifactEntity;
import com.tgu.tasktracker.dao.model.entity.TaskCommentEntity;
import com.tgu.tasktracker.dao.model.entity.TaskEntity;
import com.tgu.tasktracker.dao.model.entity.TaskQuestionEntity;
import com.tgu.tasktracker.dao.model.projection.TaskQuestionCount;
import com.tgu.tasktracker.dao.model.type.AgentRunStatus;
import com.tgu.tasktracker.dao.model.type.TaskArtifactType;
import com.tgu.tasktracker.dao.model.type.TaskIconType;
import com.tgu.tasktracker.dao.model.type.TaskStatus;
import com.tgu.tasktracker.dao.model.type.AgentRunKind;
import com.tgu.tasktracker.dao.model.type.AgentRunStatus;
import com.tgu.tasktracker.dao.model.type.TaskCommentAuthorType;
import com.tgu.tasktracker.dao.model.type.TaskCommentKind;
import com.tgu.tasktracker.exception.ImpossibleOperationException;
import com.tgu.tasktracker.exception.NotFoundException;
import com.tgu.tasktracker.exception.ValidationException;
import com.tgu.tasktracker.mapper.entity.TaskEntityMapperImpl;
import com.tgu.tasktracker.dao.model.entity.AgentRunEntity;
import com.tgu.tasktracker.service.entity.AgentRunEntityService;
import com.tgu.tasktracker.service.entity.AgentRunEntityService.LastRun;
import com.tgu.tasktracker.service.entity.TaskArtifactEntityService;
import com.tgu.tasktracker.service.entity.TaskCommentEntityService;
import com.tgu.tasktracker.service.entity.TaskEntityService;
import com.tgu.tasktracker.service.entity.TaskQuestionEntityService;
import com.tgu.tasktracker.service.entity.WorkspaceEntityService;
import com.tgu.tasktracker.service.workflow.RetryPolicy;
import com.tgu.tasktracker.utils.validator.ArtifactValidator;
import com.tgu.tasktracker.utils.validator.IconValidator;
import com.tgu.tasktracker.utils.validator.QuestionTextValidator;
import com.tgu.tasktracker.utils.validator.TaskValidator;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

@SpringJUnitConfig(classes = {TaskBoardService.class, TaskEntityMapperImpl.class, TaskValidator.class,
        QuestionTextValidator.class, IconValidator.class, ArtifactValidator.class, AppProperties.class})
@DisplayName("Класс TaskBoardService")
class TaskBoardServiceTest {

    @Autowired
    private TaskBoardService service;

    @MockitoBean
    private TaskEntityService taskService;

    @MockitoBean
    private TaskQuestionEntityService questionService;

    @MockitoBean
    private TaskArtifactEntityService artifactService;

    @MockitoBean
    private WorkspaceEntityService workspaceService;

    @MockitoBean
    private TaskDirectoryService directoryService;

    @MockitoBean
    private AgentRunEntityService agentRunService;

    @MockitoBean
    private TaskCommentEntityService commentService;

    @BeforeEach
    void setUp() {
        when(taskService.update(any())).thenAnswer(inv -> Mono.just(inv.getArgument(0)));
        when(taskService.create(any())).thenAnswer(inv -> Mono.just(inv.getArgument(0)));
        when(questionService.update(any())).thenAnswer(inv -> Mono.just(inv.getArgument(0)));
        when(questionService.create(any())).thenAnswer(inv -> Mono.just(inv.getArgument(0)));
        when(taskService.touch(any())).thenReturn(Mono.empty());
        when(artifactService.findLightByTaskId(any())).thenReturn(Flux.empty());
        when(commentService.findByTaskId(any())).thenReturn(Flux.empty());
        when(commentService.findTaskIdsWithLatestRejection()).thenReturn(Flux.empty());
        when(commentService.create(any())).thenAnswer(inv -> Mono.just(inv.getArgument(0)));
        when(artifactService.create(any())).thenAnswer(inv -> Mono.just(inv.getArgument(0)));
        when(workspaceService.getById(WORKSPACE_ID)).thenReturn(Mono.just(createTestWorkspace(true)));
        when(workspaceService.allocateNumber(WORKSPACE_ID)).thenReturn(Mono.just(7L));
        when(agentRunService.search(any(), any(), any())).thenReturn(Flux.empty());
        when(agentRunService.findActiveReview(any())).thenReturn(Mono.empty());
        when(agentRunService.setReviewApproved(any(), anyBoolean())).thenReturn(Mono.empty());
        when(directoryService.remove(any())).thenReturn(Mono.empty());
    }

    /** Создание задачи человеком в области {@code TEAM}, если область не указана. */
    private Mono<TaskEntity> create(TaskEntity task) {
        if (task.getWorkspaceId() == null) {
            task.setWorkspaceId(WORKSPACE_ID);
        }
        return service.createTask(task, ActorType.HUMAN);
    }

    private void givenTask(TaskStatus status) {
        when(taskService.getById(TASK_ID)).thenReturn(Mono.just(createTestTask(status)));
        when(taskService.getLightById(TASK_ID)).thenReturn(Mono.just(createTestTask(status)));
    }

    private void givenNoTask() {
        NotFoundException notFound = new NotFoundException("Task not found", "Задача не найдена");
        when(taskService.getById(TASK_ID)).thenReturn(Mono.error(notFound));
        when(taskService.getLightById(TASK_ID)).thenReturn(Mono.error(notFound));
    }

    @Nested
    @DisplayName("Создание задачи")
    class Create {

        @Test
        @DisplayName("Статус по умолчанию BACKLOG и иконка по умолчанию")
        void testOk() {
            TaskEntity input = TaskEntity.builder().title("Новая").build();

            StepVerifier.create(create(input))
                    .expectNextMatches(t -> t.getStatus() == TaskStatus.BACKLOG
                            && t.getIconType() == TaskIconType.DEFAULT && t.getId() == null)
                    .verifyComplete();
        }

        @Test
        @DisplayName("Явно указанный статус сохраняется")
        void testExplicitStatus() {
            TaskEntity input = TaskEntity.builder().title("Новая").status(TaskStatus.IN_PROGRESS).build();

            StepVerifier.create(create(input))
                    .expectNextMatches(t -> t.getStatus() == TaskStatus.IN_PROGRESS)
                    .verifyComplete();
        }

        @Test
        @DisplayName("Пустой заголовок")
        void testBlankTitle() {
            StepVerifier.create(create(TaskEntity.builder().title("  ").build()))
                    .expectErrorMatches(e -> e instanceof ValidationException v
                            && v.getUserMessage().equals("Заголовок задачи обязателен"))
                    .verify();

            verify(taskService, never()).create(any());
        }

        @Test
        @DisplayName("Заголовок длиннее 200 символов")
        void testLongTitle() {
            StepVerifier.create(create(TaskEntity.builder().title("x".repeat(201)).build()))
                    .expectError(ValidationException.class)
                    .verify();
        }
    }

    @Nested
    @DisplayName("Рабочая область, номер и исполнение по наследству")
    class WorkspaceAndNumber {

        @Test
        @DisplayName("Номер берётся из счётчика области, ключ собирается из кода и номера")
        void testNumber() {
            StepVerifier.create(create(TaskEntity.builder().title("Новая").build()))
                    .expectNextMatches(t -> t.getNumber() == 7L && "TEAM".equals(t.getWorkspaceCode())
                            && WORKSPACE_ID.equals(t.getWorkspaceId()))
                    .verifyComplete();
        }

        @Test
        @DisplayName("aiExecution не указан — берётся значение области")
        void testInheritAiExecution() {
            when(workspaceService.getById(WORKSPACE_ID)).thenReturn(Mono.just(createTestWorkspace(false)));

            StepVerifier.create(create(TaskEntity.builder().title("Новая").build()))
                    .expectNextMatches(t -> Boolean.FALSE.equals(t.getAiExecution()))
                    .verifyComplete();
        }

        @Test
        @DisplayName("Явное значение aiExecution приоритетнее значения области")
        void testExplicitAiExecutionWins() {
            when(workspaceService.getById(WORKSPACE_ID)).thenReturn(Mono.just(createTestWorkspace(false)));

            StepVerifier.create(create(TaskEntity.builder().title("Новая").aiExecution(true).build()))
                    .expectNextMatches(t -> Boolean.TRUE.equals(t.getAiExecution()))
                    .verifyComplete();
        }

        @Test
        @DisplayName("Без рабочей области — ValidationException, номер не выдаётся")
        void testNoWorkspace() {
            StepVerifier.create(service.createTask(TaskEntity.builder().title("Новая").build(), ActorType.HUMAN))
                    .expectError(ValidationException.class).verify();

            verify(workspaceService, never()).allocateNumber(any());
            verify(taskService, never()).create(any());
        }

        @Test
        @DisplayName("Неизвестная область — NotFoundException")
        void testUnknownWorkspace() {
            when(workspaceService.getById(WORKSPACE_ID))
                    .thenReturn(Mono.error(new NotFoundException("Workspace not found", "Рабочая область не найдена")));

            StepVerifier.create(create(TaskEntity.builder().title("Новая").build()))
                    .expectError(NotFoundException.class).verify();

            verify(taskService, never()).create(any());
        }

        @Test
        @DisplayName("Задача агента помечается createdByAgent, задача человека — нет")
        void testCreatedByAgent() {
            StepVerifier.create(service.createTask(
                            TaskEntity.builder().title("Новая").workspaceId(WORKSPACE_ID).build(), ActorType.AGENT))
                    .expectNextMatches(t -> Boolean.TRUE.equals(t.getCreatedByAgent()))
                    .verifyComplete();
            StepVerifier.create(create(TaskEntity.builder().title("Новая").build()))
                    .expectNextMatches(t -> Boolean.FALSE.equals(t.getCreatedByAgent()))
                    .verifyComplete();
        }

        @Test
        @DisplayName("Редактирование не меняет область, номер и признак создания агентом")
        void testUpdateKeepsKey() {
            givenTask(TaskStatus.BACKLOG);
            TaskEntity source = TaskEntity.builder().title("Новое").workspaceId(UUID.randomUUID()).number(99L)
                    .createdByAgent(true).build();

            StepVerifier.create(service.updateTask(TASK_ID, source))
                    .assertNext(t -> {
                        assertEquals(WORKSPACE_ID, t.getWorkspaceId());
                        assertEquals(1L, t.getNumber());
                        assertFalse(t.getCreatedByAgent());
                        assertTrue(t.getTitle().equals("Новое"));
                    })
                    .verifyComplete();
        }
    }

    @Nested
    @DisplayName("Операции агента: область по коду, исполнение, ключи")
    class AgentOperations {

        @Test
        @DisplayName("Создание в области по коду (регистр не важен)")
        void testCreateInWorkspace() {
            when(workspaceService.getByCode("team")).thenReturn(Mono.just(createTestWorkspace(true)));

            StepVerifier.create(service.createTaskInWorkspace("team", TaskEntity.builder().title("Новая").build(), ActorType.AGENT))
                    .expectNextMatches(t -> WORKSPACE_ID.equals(t.getWorkspaceId()) && Boolean.TRUE.equals(t.getCreatedByAgent()))
                    .verifyComplete();
        }

        @Test
        @DisplayName("Неизвестный код области — NotFoundException")
        void testCreateUnknownWorkspace() {
            when(workspaceService.getByCode("NOPE")).thenReturn(Mono.error(
                    new NotFoundException("Workspace not found", "Рабочая область не найдена")));

            StepVerifier.create(service.createTaskInWorkspace("NOPE", TaskEntity.builder().title("Новая").build(), ActorType.AGENT))
                    .expectError(NotFoundException.class).verify();
            verify(taskService, never()).create(any());
        }

        @Test
        @DisplayName("Агент меняет исполнение у созданной им задачи")
        void testChangeManualOwn() {
            TaskEntity existing = createTestTask(TaskStatus.BACKLOG);
            existing.setCreatedByAgent(true);
            existing.setAiExecution(false);
            when(taskService.getById(TASK_ID)).thenReturn(Mono.just(existing));

            StepVerifier.create(service.changeAiExecutionByAgent(TASK_ID, true))
                    .expectNextMatches(t -> Boolean.TRUE.equals(t.getAiExecution()))
                    .verifyComplete();
        }

        @Test
        @DisplayName("Перевод своей задачи на ручное исполнение сбрасывает агента и модель")
        void testChangeManualToTrueClearsAgent() {
            TaskEntity existing = createTestTask(TaskStatus.BACKLOG);
            existing.setCreatedByAgent(true);
            existing.setAiExecution(true);
            existing.setAgent("codex");
            existing.setAgentModel("gpt-5");
            when(taskService.getById(TASK_ID)).thenReturn(Mono.just(existing));

            StepVerifier.create(service.changeAiExecutionByAgent(TASK_ID, false))
                    .expectNextMatches(t -> Boolean.FALSE.equals(t.getAiExecution()) && t.getAgent() == null && t.getAgentModel() == null)
                    .verifyComplete();
        }

        @Test
        @DisplayName("Исполнение чужой (созданной человеком) задачи агент менять не может")
        void testChangeManualForeign() {
            TaskEntity existing = createTestTask(TaskStatus.BACKLOG);
            existing.setAiExecution(false);
            when(taskService.getById(TASK_ID)).thenReturn(Mono.just(existing));

            StepVerifier.create(service.changeAiExecutionByAgent(TASK_ID, true))
                    .expectError(ImpossibleOperationException.class).verify();
            verify(taskService, never()).update(any());
        }

        @Test
        @DisplayName("update_task без aiExecution: задачу с ручным исполнением менять нельзя")
        void testUpdateManualTaskDenied() {
            TaskEntity existing = createTestTask(TaskStatus.BACKLOG);
            existing.setAiExecution(false);
            when(taskService.getLightById(TASK_ID)).thenReturn(Mono.just(existing));

            StepVerifier.create(service.updateTaskByAgent(TASK_ID, "Новое", null, null, null))
                    .expectError(ImpossibleOperationException.class).verify();
        }

        @Test
        @DisplayName("update_task: включить AI-исполнение у своей задачи и сразу изменить заголовок")
        void testUpdateUnmarkAndPatch() {
            TaskEntity existing = createTestTask(TaskStatus.BACKLOG);
            existing.setCreatedByAgent(true);
            existing.setAiExecution(false);
            when(taskService.getById(TASK_ID)).thenAnswer(inv -> Mono.just(existing));
            when(taskService.getLightById(TASK_ID)).thenAnswer(inv -> Mono.just(existing));

            StepVerifier.create(service.updateTaskByAgent(TASK_ID, "Новое", null, null, true))
                    .expectNextMatches(t -> "Новое".equals(t.getTitle()) && Boolean.TRUE.equals(t.getAiExecution()))
                    .verifyComplete();
        }

        @Test
        @DisplayName("update_task: только aiExecution — без правки полей")
        void testUpdateOnlyManual() {
            TaskEntity existing = createTestTask(TaskStatus.BACKLOG);
            existing.setCreatedByAgent(true);
            existing.setAiExecution(true);
            when(taskService.getById(TASK_ID)).thenAnswer(inv -> Mono.just(existing));
            when(taskService.getLightById(TASK_ID)).thenAnswer(inv -> Mono.just(existing));

            StepVerifier.create(service.updateTaskByAgent(TASK_ID, null, null, null, false))
                    .expectNextMatches(t -> Boolean.FALSE.equals(t.getAiExecution()))
                    .verifyComplete();
        }

        @Test
        @DisplayName("Список по коду области возвращает только её задачи; неизвестный код — NotFoundException")
        void testListByWorkspace() {
            TaskEntity own = createTestTask(TaskStatus.BACKLOG);
            TaskEntity foreign = createTestTask(TaskStatus.BACKLOG);
            foreign.setId(UUID.randomUUID());
            foreign.setWorkspaceId(UUID.randomUUID());
            when(workspaceService.getByCode("TEAM")).thenReturn(Mono.just(createTestWorkspace(true)));
            when(taskService.findAllLight(null)).thenReturn(Flux.just(own, foreign));
            when(questionService.countByTask()).thenReturn(Flux.empty());

            StepVerifier.create(service.listTasks(null, "TEAM"))
                    .expectNextMatches(summary -> summary.task().getId().equals(TASK_ID))
                    .verifyComplete();

            when(workspaceService.getByCode("NOPE")).thenReturn(Mono.error(
                    new NotFoundException("Workspace not found", "Рабочая область не найдена")));
            StepVerifier.create(service.listTasks(null, "NOPE")).expectError(NotFoundException.class).verify();
        }

        @Test
        @DisplayName("Ключ разрешается в UUID через сервис задач")
        void testResolveTaskId() {
            when(taskService.resolveId("TEAM-1")).thenReturn(Mono.just(TASK_ID));

            StepVerifier.create(service.resolveTaskId("TEAM-1")).expectNext(TASK_ID).verifyComplete();
        }
    }

    @Nested
    @DisplayName("Очистка каталога задачи")
    class DirectoryCleanup {

        private TaskEntity existing(TaskStatus status) {
            TaskEntity task = createTestTask(status);
            when(taskService.getById(TASK_ID)).thenAnswer(inv -> Mono.just(task));
            when(taskService.getLightById(TASK_ID)).thenAnswer(inv -> Mono.just(task));
            when(taskService.deleteById(TASK_ID)).thenReturn(Mono.empty());
            return task;
        }

        @Test
        @DisplayName("Перевод в DONE без активного запуска удаляет каталог")
        void testDone() {
            existing(TaskStatus.CHECKING);

            StepVerifier.create(service.changeStatus(TASK_ID, TaskStatus.DONE, ActorType.HUMAN))
                    .expectNextMatches(t -> t.getStatus() == TaskStatus.DONE).verifyComplete();

            verify(directoryService).remove(any(TaskEntity.class));
        }

        @Test
        @DisplayName("Перевод в DONE при активном запуске каталог не трогает")
        void testDoneWithActiveRun() {
            existing(TaskStatus.CHECKING);
            when(agentRunService.search(TASK_ID, null, true)).thenReturn(Flux.just(AgentRunEntity.builder().taskId(TASK_ID).build()));

            StepVerifier.create(service.changeStatus(TASK_ID, TaskStatus.DONE, ActorType.HUMAN))
                    .expectNextCount(1).verifyComplete();

            verify(directoryService, never()).remove(any());
        }

        @Test
        @DisplayName("Другие статусы каталог не трогают")
        void testOtherStatus() {
            existing(TaskStatus.BACKLOG);

            StepVerifier.create(service.changeStatus(TASK_ID, TaskStatus.CHECKING, ActorType.HUMAN))
                    .expectNextCount(1).verifyComplete();

            verify(directoryService, never()).remove(any());
        }

        @Test
        @DisplayName("Агент не может перевести в DONE — каталог не трогается")
        void testAgentDone() {
            existing(TaskStatus.CHECKING);

            StepVerifier.create(service.changeStatus(TASK_ID, TaskStatus.DONE, ActorType.AGENT))
                    .expectError(ImpossibleOperationException.class).verify();

            verify(directoryService, never()).remove(any());
        }

        @Test
        @DisplayName("Сбой очистки не меняет результат смены статуса")
        void testCleanupFailure() {
            existing(TaskStatus.CHECKING);
            when(directoryService.remove(any())).thenReturn(Mono.error(new IllegalStateException("disk")));

            StepVerifier.create(service.changeStatus(TASK_ID, TaskStatus.DONE, ActorType.HUMAN))
                    .expectNextMatches(t -> t.getStatus() == TaskStatus.DONE).verifyComplete();
        }

        @Test
        @DisplayName("Удаление задачи удаляет каталог; без каталога операция успешна")
        void testDelete() {
            existing(TaskStatus.BACKLOG);

            StepVerifier.create(service.deleteTask(TASK_ID)).verifyComplete();

            verify(taskService).deleteById(TASK_ID);
            verify(directoryService).remove(any(TaskEntity.class));
        }

        @Test
        @DisplayName("Удаление задачи с активным запуском каталог не трогает, сбой очистки не мешает")
        void testDeleteWithActiveRunOrFailure() {
            existing(TaskStatus.IN_PROGRESS);
            when(agentRunService.search(TASK_ID, null, true)).thenReturn(Flux.just(AgentRunEntity.builder().taskId(TASK_ID).build()));

            StepVerifier.create(service.deleteTask(TASK_ID)).verifyComplete();
            verify(directoryService, never()).remove(any());

            when(agentRunService.search(TASK_ID, null, true)).thenReturn(Flux.empty());
            when(directoryService.remove(any())).thenReturn(Mono.error(new IllegalStateException("disk")));
            StepVerifier.create(service.deleteTask(TASK_ID)).verifyComplete();
        }
    }

    @Nested
    @DisplayName("Список и карточка")
    class Read {

        @Test
        @DisplayName("Список со счётчиками вопросов")
        void testList() {
            when(taskService.findAllLight(null)).thenReturn(Flux.just(createTestTask(TaskStatus.BACKLOG)));
            when(questionService.countByTask()).thenReturn(Flux.just(new TaskQuestionCount(TASK_ID, 3, 2)));

            StepVerifier.create(service.listTasks(null))
                    .expectNextMatches(s -> s.questionsCount() == 3 && s.unansweredCount() == 2)
                    .verifyComplete();
        }

        @Test
        @DisplayName("Задача без вопросов имеет нулевые счётчики")
        void testListNoQuestions() {
            when(taskService.findAllLight(TaskStatus.DONE)).thenReturn(Flux.just(createTestTask(TaskStatus.DONE)));
            when(questionService.countByTask()).thenReturn(Flux.empty());

            StepVerifier.create(service.listTasks(TaskStatus.DONE))
                    .expectNextMatches(s -> s.questionsCount() == 0 && s.unansweredCount() == 0)
                    .verifyComplete();
        }

        @Test
        @DisplayName("Карточка с вопросами")
        void testGet() {
            givenTask(TaskStatus.BACKLOG);
            when(questionService.findByTaskId(TASK_ID)).thenReturn(Flux.just(createTestQuestion(null)));

            StepVerifier.create(service.getTask(TASK_ID))
                    .expectNextMatches(d -> d.questions().size() == 1 && d.task().getId().equals(TASK_ID))
                    .verifyComplete();
        }

        @Test
        @DisplayName("Неизвестная задача -> 404")
        void testGetNotFound() {
            givenNoTask();
            when(questionService.findByTaskId(TASK_ID)).thenReturn(Flux.empty());

            StepVerifier.create(service.getTask(TASK_ID)).expectError(NotFoundException.class).verify();
        }
    }

    @Nested
    @DisplayName("Редактирование и статус")
    class Update {

        @Test
        @DisplayName("PUT меняет поля, но не иконку; пустой статус не затирает текущий")
        void testUpdate() {
            TaskEntity existing = createTestTask(TaskStatus.IN_PROGRESS);
            existing.setIconType(TaskIconType.EMOJI);
            existing.setIconEmoji("🚀");
            when(taskService.getById(TASK_ID)).thenReturn(Mono.just(existing));
            TaskEntity source = TaskEntity.builder().title("Новое имя").description("Новое описание").build();

            StepVerifier.create(service.updateTask(TASK_ID, source))
                    .expectNextMatches(t -> t.getTitle().equals("Новое имя")
                            && t.getDescription().equals("Новое описание")
                            && t.getStatus() == TaskStatus.IN_PROGRESS
                            && t.getIconType() == TaskIconType.EMOJI && t.getDueDate() == null)
                    .verifyComplete();
        }

        @Test
        @DisplayName("PUT с пустым заголовком")
        void testUpdateBlankTitle() {
            givenTask(TaskStatus.BACKLOG);

            StepVerifier.create(service.updateTask(TASK_ID, TaskEntity.builder().title("").build()))
                    .expectError(ValidationException.class)
                    .verify();
            verify(taskService, never()).update(any());
        }

        @Test
        @DisplayName("Смена статуса на любой, в том числе перескоком")
        void testChangeStatus() {
            givenTask(TaskStatus.BACKLOG);

            StepVerifier.create(service.changeStatus(TASK_ID, TaskStatus.CHECKING, ActorType.HUMAN))
                    .expectNextMatches(t -> t.getStatus() == TaskStatus.CHECKING)
                    .verifyComplete();
        }

        @Test
        @DisplayName("Из REVISION в любой статус")
        void testChangeFromRevision() {
            givenTask(TaskStatus.REVISION);

            StepVerifier.create(service.changeStatus(TASK_ID, TaskStatus.ANALYSE, ActorType.HUMAN))
                    .expectNextMatches(t -> t.getStatus() == TaskStatus.ANALYSE)
                    .verifyComplete();
        }

        @Test
        @DisplayName("Статус не указан")
        void testChangeStatusNull() {
            StepVerifier.create(service.changeStatus(TASK_ID, null, ActorType.HUMAN)).expectError(ValidationException.class).verify();
        }

        @Test
        @DisplayName("Агент не может перевести задачу в DONE, статус не меняется")
        void testAgentCannotMoveToDone() {
            givenTask(TaskStatus.CHECKING);

            StepVerifier.create(service.changeStatus(TASK_ID, TaskStatus.DONE, ActorType.AGENT))
                    .expectError(ImpossibleOperationException.class).verify();
            verify(taskService, never()).update(any());
        }

        @Test
        @DisplayName("Агент может перевести задачу максимум в CHECKING")
        void testAgentMovesToChecking() {
            givenTask(TaskStatus.IN_PROGRESS);

            StepVerifier.create(service.changeStatus(TASK_ID, TaskStatus.CHECKING, ActorType.AGENT))
                    .expectNextMatches(t -> t.getStatus() == TaskStatus.CHECKING)
                    .verifyComplete();
        }

        @Test
        @DisplayName("Человек переводит задачу в DONE")
        void testHumanMovesToDone() {
            givenTask(TaskStatus.CHECKING);

            StepVerifier.create(service.changeStatus(TASK_ID, TaskStatus.DONE, ActorType.HUMAN))
                    .expectNextMatches(t -> t.getStatus() == TaskStatus.DONE)
                    .verifyComplete();
        }

        @Test
        @DisplayName("Задача с AI-Review: человек не может перевести её в DONE, сообщение подсказывает снять галочку")
        void testHumanCannotMoveAiCheckTaskToDone() {
            TaskEntity task = createTestTask(TaskStatus.CHECKING);
            task.setAiCheck(true);
            when(taskService.getById(TASK_ID)).thenReturn(Mono.just(task));

            StepVerifier.create(service.changeStatus(TASK_ID, TaskStatus.DONE, ActorType.HUMAN))
                    .expectErrorSatisfies(e -> {
                        assertTrue(e instanceof ImpossibleOperationException);
                        assertEquals("У задачи включён AI-Review: в Done её переводит только AI-Reviewer. "
                                + "Чтобы закрыть вручную, снимите галочку AI-Review", ((ImpossibleOperationException) e).getUserMessage());
                    }).verify();
            verify(taskService, never()).update(any());
        }

        @Test
        @DisplayName("Задача с AI-Review: агент-исполнитель не может перевести её в DONE")
        void testAgentCannotMoveAiCheckTaskToDone() {
            TaskEntity task = createTestTask(TaskStatus.CHECKING);
            task.setAiCheck(true);
            when(taskService.getById(TASK_ID)).thenReturn(Mono.just(task));

            StepVerifier.create(service.changeStatus(TASK_ID, TaskStatus.DONE, ActorType.AGENT))
                    .expectError(ImpossibleOperationException.class).verify();
            verify(taskService, never()).update(any());
        }

        @Test
        @DisplayName("Задача с AI-Review: AI-Reviewer переводит её в DONE и каталог очищается")
        void testReviewerMovesAiCheckTaskToDone() {
            TaskEntity task = createTestTask(TaskStatus.CHECKING);
            task.setAiCheck(true);
            when(taskService.getById(TASK_ID)).thenReturn(Mono.just(task));

            StepVerifier.create(service.changeStatus(TASK_ID, TaskStatus.DONE, ActorType.REVIEWER))
                    .expectNextMatches(t -> t.getStatus() == TaskStatus.DONE)
                    .verifyComplete();
        }

        @Test
        @DisplayName("Галочка AI-Review снята: человек переводит задачу в DONE")
        void testHumanMovesToDoneAfterAiCheckCleared() {
            TaskEntity task = createTestTask(TaskStatus.CHECKING);
            task.setAiCheck(false);
            when(taskService.getById(TASK_ID)).thenReturn(Mono.just(task));

            StepVerifier.create(service.changeStatus(TASK_ID, TaskStatus.DONE, ActorType.HUMAN))
                    .expectNextMatches(t -> t.getStatus() == TaskStatus.DONE)
                    .verifyComplete();
        }

        @Test
        @DisplayName("Статус неизвестной задачи -> 404")
        void testChangeStatusNotFound() {
            givenNoTask();

            StepVerifier.create(service.changeStatus(TASK_ID, TaskStatus.DONE, ActorType.HUMAN)).expectError(NotFoundException.class).verify();
        }

        @Test
        @DisplayName("Частичное обновление меняет только заданные поля")
        void testPatch() {
            givenTask(TaskStatus.BACKLOG);

            StepVerifier.create(service.patchTask(TASK_ID, null, "Другое описание", null))
                    .expectNextMatches(t -> t.getTitle().equals("Подготовить отчёт")
                            && t.getDescription().equals("Другое описание"))
                    .verifyComplete();
        }
    }

    @Nested
    @DisplayName("Удаление задачи")
    class Delete {

        @Test
        void testOk() {
            givenTask(TaskStatus.BACKLOG);
            when(taskService.deleteById(TASK_ID)).thenReturn(Mono.empty());

            StepVerifier.create(service.deleteTask(TASK_ID)).verifyComplete();

            verify(taskService).deleteById(TASK_ID);
        }

        @Test
        @DisplayName("Неизвестная задача -> 404, удаление не вызывается")
        void testNotFound() {
            givenNoTask();

            StepVerifier.create(service.deleteTask(TASK_ID)).expectError(NotFoundException.class).verify();
            verify(taskService, never()).deleteById(any());
        }
    }

    @Nested
    @DisplayName("Иконка")
    class Icon {

        @Test
        @DisplayName("Эмодзи")
        void testEmoji() {
            givenTask(TaskStatus.BACKLOG);

            StepVerifier.create(service.setEmojiIcon(TASK_ID, "🚀"))
                    .expectNextMatches(t -> t.getIconType() == TaskIconType.EMOJI && "🚀".equals(t.getIconEmoji()))
                    .verifyComplete();
        }

        @Test
        @DisplayName("Картинка")
        void testImage() {
            givenTask(TaskStatus.BACKLOG);

            StepVerifier.create(service.setImageIcon(TASK_ID, "image/png", new byte[]{1, 2, 3}))
                    .expectNextMatches(t -> t.getIconType() == TaskIconType.IMAGE
                            && "image/png".equals(t.getIconContentType()) && t.getIconData().length == 3)
                    .verifyComplete();
        }

        @Test
        @DisplayName("Недопустимый тип или размер")
        void testInvalidImage() {
            StepVerifier.create(service.setImageIcon(TASK_ID, "text/html", new byte[]{1}))
                    .expectError(ValidationException.class).verify();
            StepVerifier.create(service.setImageIcon(TASK_ID, "image/png", new byte[1024 * 1024 + 1]))
                    .expectError(ValidationException.class).verify();
            verify(taskService, never()).update(any());
        }

        @Test
        @DisplayName("Сброс к значению по умолчанию")
        void testReset() {
            TaskEntity existing = createTestTask(TaskStatus.BACKLOG);
            existing.setIconType(TaskIconType.IMAGE);
            existing.setIconContentType("image/png");
            existing.setIconData(new byte[]{1});
            when(taskService.getById(TASK_ID)).thenReturn(Mono.just(existing));

            StepVerifier.create(service.resetIcon(TASK_ID))
                    .expectNextMatches(t -> t.getIconType() == TaskIconType.DEFAULT
                            && t.getIconData() == null && t.getIconContentType() == null)
                    .verifyComplete();
        }
    }

    @Nested
    @DisplayName("Журнал вопросов")
    class Questions {

        @Test
        @DisplayName("Добавление вопроса переводит задачу в REVISION")
        void testAddQuestion() {
            givenTask(TaskStatus.IN_PROGRESS);
            TaskQuestionEntity input = TaskQuestionEntity.builder().text("Вопрос?").answer("подмена").build();

            StepVerifier.create(service.addQuestion(TASK_ID, input))
                    .expectNextMatches(q -> q.getTaskId().equals(TASK_ID) && q.getAnswer() == null)
                    .verifyComplete();

            ArgumentCaptor<TaskEntity> captor = ArgumentCaptor.forClass(TaskEntity.class);
            verify(taskService).update(captor.capture());
            assertEquals(TaskStatus.REVISION, captor.getValue().getStatus());
        }

        @Test
        @DisplayName("Пустой текст вопроса")
        void testAddBlankQuestion() {
            StepVerifier.create(service.addQuestion(TASK_ID, TaskQuestionEntity.builder().text(" ").build()))
                    .expectError(ValidationException.class).verify();
            verify(questionService, never()).create(any());
        }

        @Test
        @DisplayName("Вопрос к неизвестной задаче -> 404")
        void testAddQuestionNotFound() {
            givenNoTask();

            StepVerifier.create(service.addQuestion(TASK_ID, TaskQuestionEntity.builder().text("Вопрос?").build()))
                    .expectError(NotFoundException.class).verify();
            verify(questionService, never()).create(any());
        }

        @Test
        @DisplayName("Ответ сохраняется со временем, задача обновляется")
        void testAnswer() {
            givenTask(TaskStatus.REVISION);
            when(questionService.getByIdAndTaskId(QUESTION_ID, TASK_ID)).thenReturn(Mono.just(createTestQuestion(null)));

            StepVerifier.create(service.setAnswer(TASK_ID, QUESTION_ID, "PDF"))
                    .expectNextMatches(q -> "PDF".equals(q.getAnswer()) && q.getAnswerTime() != null)
                    .verifyComplete();

            verify(taskService).touch(TASK_ID);
        }

        @Test
        @DisplayName("Пустой ответ")
        void testBlankAnswer() {
            StepVerifier.create(service.setAnswer(TASK_ID, QUESTION_ID, ""))
                    .expectError(ValidationException.class).verify();
        }

        @Test
        @DisplayName("Ответ на неизвестный вопрос -> 404")
        void testAnswerQuestionNotFound() {
            givenTask(TaskStatus.BACKLOG);
            when(questionService.getByIdAndTaskId(any(), any()))
                    .thenReturn(Mono.error(new NotFoundException("Question not found", "Вопрос не найден")));

            StepVerifier.create(service.setAnswer(TASK_ID, UUID.randomUUID(), "PDF"))
                    .expectError(NotFoundException.class).verify();
            verify(taskService, never()).touch(any());
        }

        @Test
        @DisplayName("Удаление ответа оставляет вопрос")
        void testDeleteAnswer() {
            givenTask(TaskStatus.BACKLOG);
            when(questionService.getByIdAndTaskId(QUESTION_ID, TASK_ID)).thenReturn(Mono.just(createTestQuestion("PDF")));

            StepVerifier.create(service.deleteAnswer(TASK_ID, QUESTION_ID))
                    .expectNextMatches(q -> q.getAnswer() == null && q.getAnswerTime() == null
                            && q.getText() != null)
                    .verifyComplete();

            verify(questionService, never()).deleteByIdAndTaskId(any(), any());
            verify(taskService).touch(TASK_ID);
        }

        @Test
        @DisplayName("Удаление вопроса обновляет задачу")
        void testDeleteQuestion() {
            givenTask(TaskStatus.BACKLOG);
            when(questionService.deleteByIdAndTaskId(QUESTION_ID, TASK_ID)).thenReturn(Mono.empty());

            StepVerifier.create(service.deleteQuestion(TASK_ID, QUESTION_ID)).verifyComplete();

            verify(questionService).deleteByIdAndTaskId(QUESTION_ID, TASK_ID);
            verify(taskService).touch(TASK_ID);
        }

        @Test
        @DisplayName("Неотвеченные вопросы")
        void testUnanswered() {
            givenTask(TaskStatus.BACKLOG);
            when(questionService.findUnansweredByTaskId(TASK_ID)).thenReturn(Flux.just(createTestQuestion(null)));

            StepVerifier.create(service.getUnansweredQuestions(TASK_ID))
                    .expectNextMatches(q -> q.getAnswer() == null)
                    .verifyComplete();
        }
    }

    @Nested
    @DisplayName("Вердикт AI-Reviewer (submit_review)")
    class SubmitReview {

        private TaskEntity givenReview(TaskStatus status) {
            TaskEntity task = createTestTask(status);
            task.setAiCheck(true);
            when(taskService.getById(TASK_ID)).thenAnswer(inv -> Mono.just(task));
            when(taskService.getLightById(TASK_ID)).thenAnswer(inv -> Mono.just(task));
            AgentRunEntity run = createTestRun(AgentRunStatus.RUNNING, true);
            run.setKind(AgentRunKind.REVIEW);
            when(agentRunService.findActiveReview(TASK_ID)).thenReturn(Mono.just(run));
            return task;
        }

        private TaskCommentEntity createdComment() {
            ArgumentCaptor<TaskCommentEntity> captor = ArgumentCaptor.forClass(TaskCommentEntity.class);
            verify(commentService).create(captor.capture());
            return captor.getValue();
        }

        @Test
        @DisplayName("Замечаний нет: комментарий REVIEW_OK с текстом сервера, статус DONE, вердикт записан в запуск")
        void testApprovedCreatesOkCommentAndMovesToDone() {
            givenReview(TaskStatus.CHECKING);

            StepVerifier.create(service.submitReview(TASK_ID, true, null))
                    .expectNextMatches(t -> t.getStatus() == TaskStatus.DONE)
                    .verifyComplete();

            TaskCommentEntity comment = createdComment();
            assertEquals(TaskCommentKind.REVIEW_OK, comment.getKind());
            assertEquals(TaskCommentAuthorType.AI_REVIEWER, comment.getAuthorType());
            assertEquals("Проведена проверка агентом. Замечаний нет", comment.getText());
            verify(agentRunService).setReviewApproved(RUN_ID, true);
            verify(directoryService, never()).remove(any());
        }

        @Test
        @DisplayName("Замечаний нет и передан комментарий: он дописывается; пустой комментарий игнорируется")
        void testApprovedAppendsComment() {
            givenReview(TaskStatus.CHECKING);

            StepVerifier.create(service.submitReview(TASK_ID, true, "Мелочь: поправить README")).expectNextCount(1).verifyComplete();
            assertEquals("Проведена проверка агентом. Замечаний нет\nМелочь: поправить README", createdComment().getText());
        }

        @Test
        @DisplayName("Замечаний нет и пустой комментарий: текст только от сервера")
        void testApprovedBlankCommentIgnored() {
            givenReview(TaskStatus.CHECKING);

            StepVerifier.create(service.submitReview(TASK_ID, true, "  ")).expectNextCount(1).verifyComplete();
            assertEquals("Проведена проверка агентом. Замечаний нет", createdComment().getText());
        }

        @Test
        @DisplayName("Есть замечания: комментарий REVIEW_REJECTED с их текстом, статус ANALYSE")
        void testRejectedCreatesRejectedCommentAndMovesToAnalyse() {
            givenReview(TaskStatus.CHECKING);

            StepVerifier.create(service.submitReview(TASK_ID, false, "1. Нет тестов"))
                    .expectNextMatches(t -> t.getStatus() == TaskStatus.ANALYSE)
                    .verifyComplete();

            TaskCommentEntity comment = createdComment();
            assertEquals(TaskCommentKind.REVIEW_REJECTED, comment.getKind());
            assertEquals(TaskCommentAuthorType.AI_REVIEWER, comment.getAuthorType());
            assertEquals("1. Нет тестов", comment.getText());
            verify(agentRunService).setReviewApproved(RUN_ID, false);
        }

        @Test
        @DisplayName("Замечания без текста -> ошибка валидации, комментарий не создаётся, статус не меняется")
        void testRejectedWithoutCommentFails() {
            givenReview(TaskStatus.CHECKING);

            StepVerifier.create(service.submitReview(TASK_ID, false, " ")).expectError(ValidationException.class).verify();
            verify(commentService, never()).create(any());
            verify(taskService, never()).update(any());
        }

        @Test
        @DisplayName("Нет активного запуска REVIEW (работает исполнитель) -> ошибка")
        void testNoActiveReviewRunFails() {
            TaskEntity task = createTestTask(TaskStatus.CHECKING);
            task.setAiCheck(true);
            when(taskService.getById(TASK_ID)).thenReturn(Mono.just(task));

            StepVerifier.create(service.submitReview(TASK_ID, true, null))
                    .expectError(ImpossibleOperationException.class).verify();
            verify(commentService, never()).create(any());
        }

        @Test
        @DisplayName("Задача не в CHECKING (в том числе повторный вызов после вердикта) -> ошибка, ничего не меняется")
        void testNotCheckingFails() {
            givenReview(TaskStatus.DONE);
            StepVerifier.create(service.submitReview(TASK_ID, true, null)).expectError(ImpossibleOperationException.class).verify();

            givenReview(TaskStatus.ANALYSE);
            StepVerifier.create(service.submitReview(TASK_ID, false, "Ещё замечание")).expectError(ImpossibleOperationException.class).verify();

            verify(commentService, never()).create(any());
            verify(taskService, never()).update(any());
        }

        @Test
        @DisplayName("Во время проверки исполнительские записи запрещены, без проверки — разрешены")
        void testExecutorWriteBlockedDuringReview() {
            givenReview(TaskStatus.CHECKING);
            StepVerifier.create(service.getTaskForExecutor(TASK_ID)).expectError(ImpossibleOperationException.class).verify();

            when(agentRunService.findActiveReview(TASK_ID)).thenReturn(Mono.empty());
            StepVerifier.create(service.getTaskForExecutor(TASK_ID)).expectNextCount(1).verifyComplete();
        }

        @Test
        @DisplayName("Очистка каталога после завершения проверки: только если задача в DONE")
        void testCleanupIfDone() {
            existingForCleanup(TaskStatus.DONE);
            StepVerifier.create(service.cleanupIfDone(TASK_ID)).verifyComplete();
            verify(directoryService).remove(any(TaskEntity.class));
        }

        @Test
        @DisplayName("Задача не в DONE: каталог не удаляется")
        void testCleanupSkippedWhenNotDone() {
            existingForCleanup(TaskStatus.ANALYSE);
            StepVerifier.create(service.cleanupIfDone(TASK_ID)).verifyComplete();
            verify(directoryService, never()).remove(any());
        }

        private void existingForCleanup(TaskStatus status) {
            TaskEntity task = createTestTask(status);
            when(taskService.getLightById(TASK_ID)).thenReturn(Mono.just(task));
        }
    }

    @Nested
    @DisplayName("Комментарии к задаче")
    class Comments {

        @Test
        @DisplayName("Комментарий человека сохраняется как HUMAN/COMMENT и обновляет задачу")
        void testAddCommentOk() {
            givenTask(TaskStatus.IN_PROGRESS);

            StepVerifier.create(service.addComment(TASK_ID, "Нужно поправить README"))
                    .expectNextMatches(c -> c.getAuthorType() == TaskCommentAuthorType.HUMAN
                            && c.getKind() == TaskCommentKind.COMMENT && TASK_ID.equals(c.getTaskId())
                            && "Нужно поправить README".equals(c.getText()))
                    .verifyComplete();
            verify(taskService).touch(TASK_ID);
        }

        @Test
        @DisplayName("Пустой текст, U+FFFD и текст длиннее 10000 символов отклоняются")
        void testAddInvalidRejected() {
            givenTask(TaskStatus.IN_PROGRESS);

            StepVerifier.create(service.addComment(TASK_ID, " ")).expectError(ValidationException.class).verify();
            StepVerifier.create(service.addComment(TASK_ID, "текст �")).expectError(ValidationException.class).verify();
            StepVerifier.create(service.addComment(TASK_ID, "а".repeat(10_001))).expectError(ValidationException.class).verify();
            verify(commentService, never()).create(any());
        }

        @Test
        @DisplayName("Обычный комментарий удаляется, задача обновляется")
        void testDeleteCommentOk() {
            givenTask(TaskStatus.IN_PROGRESS);
            when(commentService.getByIdAndTaskId(COMMENT_ID, TASK_ID))
                    .thenReturn(Mono.just(createTestComment(TaskCommentKind.COMMENT)));
            when(commentService.deleteByIdAndTaskId(COMMENT_ID, TASK_ID)).thenReturn(Mono.empty());

            StepVerifier.create(service.deleteComment(TASK_ID, COMMENT_ID)).verifyComplete();
            verify(commentService).deleteByIdAndTaskId(COMMENT_ID, TASK_ID);
            verify(taskService).touch(TASK_ID);
        }

        @Test
        @DisplayName("Вердикт AI-Reviewer удалить нельзя")
        void testDeleteVerdictRejected() {
            givenTask(TaskStatus.IN_PROGRESS);
            when(commentService.getByIdAndTaskId(COMMENT_ID, TASK_ID))
                    .thenReturn(Mono.just(createTestComment(TaskCommentKind.REVIEW_REJECTED)));

            StepVerifier.create(service.deleteComment(TASK_ID, COMMENT_ID))
                    .expectError(ImpossibleOperationException.class).verify();
            verify(commentService, never()).deleteByIdAndTaskId(any(), any());
        }

        @Test
        @DisplayName("В списке задач отмечены задачи, у которых последний комментарий — замечания AI-Reviewer")
        void testListTasksMarksReviewRejected() {
            TaskEntity rejected = createTestTask(TaskStatus.ANALYSE);
            TaskEntity other = createTestTask(TaskStatus.ANALYSE);
            other.setId(java.util.UUID.randomUUID());
            when(taskService.findAllLight(null)).thenReturn(Flux.just(rejected, other));
            when(questionService.countByTask()).thenReturn(Flux.empty());
            when(commentService.findTaskIdsWithLatestRejection()).thenReturn(Flux.just(rejected.getId()));

            StepVerifier.create(service.listTasks(null).collectList())
                    .expectNextMatches(list -> list.get(0).reviewRejected() && !list.get(1).reviewRejected())
                    .verifyComplete();
        }

        @Test
        @DisplayName("В карточке флаг замечаний выводится из последнего комментария: после комментария человека он снят")
        void testGetTaskReviewRejectedFlag() {
            givenTask(TaskStatus.ANALYSE);
            when(questionService.findByTaskId(TASK_ID)).thenReturn(Flux.empty());
            when(commentService.findByTaskId(TASK_ID)).thenReturn(Flux.just(createTestComment(TaskCommentKind.REVIEW_REJECTED)));
            StepVerifier.create(service.getTask(TASK_ID)).expectNextMatches(d -> d.reviewRejected()).verifyComplete();

            when(commentService.findByTaskId(TASK_ID)).thenReturn(Flux.just(
                    createTestComment(TaskCommentKind.REVIEW_REJECTED), createTestComment(TaskCommentKind.COMMENT)));
            StepVerifier.create(service.getTask(TASK_ID)).expectNextMatches(d -> !d.reviewRejected()).verifyComplete();
        }

        @Test
        @DisplayName("Карточка задачи содержит комментарии в порядке создания")
        void testGetTaskContainsComments() {
            givenTask(TaskStatus.IN_PROGRESS);
            when(questionService.findByTaskId(TASK_ID)).thenReturn(Flux.empty());
            when(commentService.findByTaskId(TASK_ID)).thenReturn(Flux.just(
                    createTestComment(TaskCommentKind.COMMENT), createTestComment(TaskCommentKind.REVIEW_OK)));

            StepVerifier.create(service.getTask(TASK_ID))
                    .expectNextMatches(d -> d.comments().size() == 2 && d.comments().get(1).getKind() == TaskCommentKind.REVIEW_OK)
                    .verifyComplete();
        }
    }

    @Nested
    @DisplayName("Метка AI-Review (aiCheck)")
    class AiCheck {

        @Test
        @DisplayName("aiCheck не указан — берётся значение области; явное значение приоритетнее")
        void testCreateInheritsAiCheckFromWorkspace() {
            when(workspaceService.getById(WORKSPACE_ID)).thenReturn(Mono.just(createTestWorkspace(true, true)));

            StepVerifier.create(create(TaskEntity.builder().title("Н").build()))
                    .expectNextMatches(t -> Boolean.TRUE.equals(t.getAiCheck()))
                    .verifyComplete();
            StepVerifier.create(create(TaskEntity.builder().title("Н").aiCheck(false).build()))
                    .expectNextMatches(t -> Boolean.FALSE.equals(t.getAiCheck()))
                    .verifyComplete();
        }

        @Test
        @DisplayName("Ручное исполнение в запросе обнуляет aiCheck, даже если он задан")
        void testManualExecutionForcesAiCheckFalse() {
            StepVerifier.create(create(TaskEntity.builder().title("Н").aiExecution(false).aiCheck(true).build()))
                    .expectNextMatches(t -> Boolean.FALSE.equals(t.getAiCheck()))
                    .verifyComplete();
        }

        @Test
        @DisplayName("Область с ручным исполнением и aiCheck=true не даёт задаче aiCheck")
        void testWorkspaceManualExecutionNeverGivesAiCheck() {
            when(workspaceService.getById(WORKSPACE_ID)).thenReturn(Mono.just(createTestWorkspace(false, true)));

            StepVerifier.create(create(TaskEntity.builder().title("Н").build()))
                    .expectNextMatches(t -> Boolean.FALSE.equals(t.getAiExecution()) && Boolean.FALSE.equals(t.getAiCheck()))
                    .verifyComplete();
        }

        @Test
        @DisplayName("Перевод на ручное исполнение сбрасывает aiCheck, агента и модель")
        void testUpdateToManualExecutionResetsAiCheckAndAgent() {
            TaskEntity existing = createTestTask(TaskStatus.IN_PROGRESS);
            existing.setAiCheck(true);
            existing.setAgent("pi");
            existing.setAgentModel("anthropic/claude");
            when(taskService.getById(TASK_ID)).thenReturn(Mono.just(existing));

            StepVerifier.create(service.updateTask(TASK_ID, TaskEntity.builder().title("Н").aiExecution(false).build()))
                    .expectNextMatches(t -> Boolean.FALSE.equals(t.getAiCheck()) && t.getAgent() == null
                            && t.getAgentModel() == null)
                    .verifyComplete();
        }

        @Test
        @DisplayName("Редактирование без поля aiCheck не меняет его")
        void testUpdateKeepsAiCheckWhenFieldAbsent() {
            TaskEntity existing = createTestTask(TaskStatus.IN_PROGRESS);
            existing.setAiCheck(true);
            when(taskService.getById(TASK_ID)).thenReturn(Mono.just(existing));

            StepVerifier.create(service.updateTask(TASK_ID, TaskEntity.builder().title("Н").build()))
                    .expectNextMatches(t -> Boolean.TRUE.equals(t.getAiCheck()))
                    .verifyComplete();
        }
    }

    @Nested
    @DisplayName("Исполнение задачи и ожидание ответа")
    class ExecutionAndAwait {

        @Test
        @DisplayName("Новая задача по умолчанию с AI-исполнением")
        void testDefaultNotManual() {
            StepVerifier.create(create(TaskEntity.builder().title("Новая").build()))
                    .expectNextMatches(t -> Boolean.TRUE.equals(t.getAiExecution()))
                    .verifyComplete();
        }

        @Test
        @DisplayName("Ручное исполнение задаётся при создании и меняется при редактировании")
        void testSetAndClearManual() {
            StepVerifier.create(create(TaskEntity.builder().title("Н").aiExecution(false).build()))
                    .expectNextMatches(t -> Boolean.FALSE.equals(t.getAiExecution()))
                    .verifyComplete();

            TaskEntity existing = createTestTask(TaskStatus.IN_PROGRESS);
            existing.setAiExecution(false);
            when(taskService.getById(TASK_ID)).thenReturn(Mono.just(existing));
            StepVerifier.create(service.updateTask(TASK_ID, TaskEntity.builder().title("Н").aiExecution(true).build()))
                    .expectNextMatches(t -> Boolean.TRUE.equals(t.getAiExecution()))
                    .verifyComplete();
        }

        @Test
        @DisplayName("Задача с ручным исполнением создаётся без агента")
        void testManualCreatedWithoutAgent() {
            StepVerifier.create(create(TaskEntity.builder().title("Н").aiExecution(false).agent("codex").build()))
                    .expectNextMatches(t -> t.getAgent() == null)
                    .verifyComplete();
        }

        @Test
        @DisplayName("При переводе AI-задачи на ручное исполнение агент сбрасывается")
        void testAgentClearedOnManual() {
            TaskEntity existing = createTestTask(TaskStatus.IN_PROGRESS);
            existing.setAgent("codex");
            when(taskService.getById(TASK_ID)).thenReturn(Mono.just(existing));

            StepVerifier.create(service.updateTask(TASK_ID, TaskEntity.builder().title("Н").aiExecution(false).build()))
                    .expectNextMatches(t -> t.getAgent() == null)
                    .verifyComplete();
        }

        @Test
        @DisplayName("AI-задача сохраняет выбранного агента")
        void testAgentKeptForAi() {
            TaskEntity existing = createTestTask(TaskStatus.IN_PROGRESS);
            existing.setAiExecution(true);
            when(taskService.getById(TASK_ID)).thenReturn(Mono.just(existing));

            StepVerifier.create(service.updateTask(TASK_ID, TaskEntity.builder().title("Н").agent("codex").build()))
                    .expectNextMatches(t -> "codex".equals(t.getAgent()))
                    .verifyComplete();
        }

        @Test
        @DisplayName("Задача с ручным исполнением создаётся без модели агента")
        void testManualCreatedWithoutModel() {
            StepVerifier.create(create(TaskEntity.builder().title("Н").aiExecution(false)
                            .agent("codex").agentModel("gpt-5").build()))
                    .expectNextMatches(t -> t.getAgentModel() == null)
                    .verifyComplete();
        }

        @Test
        @DisplayName("При переводе AI-задачи на ручное исполнение модель агента сбрасывается")
        void testModelClearedOnManual() {
            TaskEntity existing = createTestTask(TaskStatus.IN_PROGRESS);
            existing.setAgent("codex");
            existing.setAgentModel("gpt-5");
            when(taskService.getById(TASK_ID)).thenReturn(Mono.just(existing));

            StepVerifier.create(service.updateTask(TASK_ID, TaskEntity.builder().title("Н").aiExecution(false).build()))
                    .expectNextMatches(t -> t.getAgentModel() == null)
                    .verifyComplete();
        }

        @Test
        @DisplayName("AI-задача сохраняет выбранную модель, а редактирование без модели её не меняет")
        void testModelKeptForAi() {
            TaskEntity existing = createTestTask(TaskStatus.IN_PROGRESS);
            existing.setAiExecution(true);
            existing.setAgentModel("old/model");
            when(taskService.getById(TASK_ID)).thenReturn(Mono.just(existing));

            StepVerifier.create(service.updateTask(TASK_ID, TaskEntity.builder().title("Н").build()))
                    .expectNextMatches(t -> "old/model".equals(t.getAgentModel()))
                    .verifyComplete();
            StepVerifier.create(service.updateTask(TASK_ID, TaskEntity.builder().title("Н").agentModel("new/model").build()))
                    .expectNextMatches(t -> "new/model".equals(t.getAgentModel()))
                    .verifyComplete();
        }

        @Test
        @DisplayName("Пустая строка вместо модели сбрасывает её на модель агента по умолчанию")
        void testModelReset() {
            TaskEntity existing = createTestTask(TaskStatus.IN_PROGRESS);
            existing.setAiExecution(true);
            existing.setAgentModel("old/model");
            when(taskService.getById(TASK_ID)).thenReturn(Mono.just(existing));

            StepVerifier.create(service.updateTask(TASK_ID, TaskEntity.builder().title("Н").agentModel("").build()))
                    .expectNextMatches(t -> t.getAgentModel() == null)
                    .verifyComplete();
        }

        @Test
        @DisplayName("Редактирование без поля aiExecution не меняет исполнение")
        void testManualKept() {
            TaskEntity existing = createTestTask(TaskStatus.IN_PROGRESS);
            existing.setAiExecution(false);
            when(taskService.getById(TASK_ID)).thenReturn(Mono.just(existing));

            StepVerifier.create(service.updateTask(TASK_ID, TaskEntity.builder().title("Н").build()))
                    .expectNextMatches(t -> Boolean.FALSE.equals(t.getAiExecution()))
                    .verifyComplete();
        }

        @Test
        @DisplayName("Агент не может взять задачу с ручным исполнением")
        void testAgentDenied() {
            TaskEntity manual = createTestTask(TaskStatus.BACKLOG);
            manual.setAiExecution(false);
            when(taskService.getLightById(TASK_ID)).thenReturn(Mono.just(manual));

            StepVerifier.create(service.getTaskForAgent(TASK_ID)).expectError(ImpossibleOperationException.class).verify();
        }

        @Test
        @DisplayName("Обычная задача доступна агенту")
        void testAgentAllowed() {
            givenTask(TaskStatus.BACKLOG);

            StepVerifier.create(service.getTaskForAgent(TASK_ID)).expectNextCount(1).verifyComplete();
        }

        @Test
        @DisplayName("Ожидание возвращает ответ, как только он появился")
        void testAwaitAnswered() {
            givenTask(TaskStatus.REVISION);
            when(questionService.getByIdAndTaskId(QUESTION_ID, TASK_ID))
                    .thenReturn(Mono.just(createTestQuestion(null)), Mono.just(createTestQuestion("PDF")));

            StepVerifier.create(service.awaitAnswer(TASK_ID, QUESTION_ID, Duration.ofSeconds(10)))
                    .expectNextMatches(q -> "PDF".equals(q.getAnswer()))
                    .verifyComplete();
        }

        @Test
        @DisplayName("Без ответа ожидание завершается пустым результатом")
        void testAwaitTimeout() {
            givenTask(TaskStatus.REVISION);
            when(questionService.getByIdAndTaskId(QUESTION_ID, TASK_ID)).thenReturn(Mono.just(createTestQuestion(null)));

            StepVerifier.create(service.awaitAnswer(TASK_ID, QUESTION_ID, Duration.ofSeconds(2))).verifyComplete();
        }
    }

    @Nested
    @DisplayName("Решение и артефакты")
    class SolutionAndArtifacts {

        @Test
        @DisplayName("Решение записывается и очищается пустой строкой")
        void testSolution() {
            givenTask(TaskStatus.IN_PROGRESS);

            StepVerifier.create(service.setSolution(TASK_ID, "## Итог\n\nГотово"))
                    .expectNextMatches(t -> "## Итог\n\nГотово".equals(t.getSolution()))
                    .verifyComplete();
            StepVerifier.create(service.setSolution(TASK_ID, null))
                    .expectNextMatches(t -> "".equals(t.getSolution()))
                    .verifyComplete();
        }

        @Test
        @DisplayName("Решение с U+FFFD (неверная кодировка) -> ошибка, задача не меняется")
        void testSolutionReplacementChar() {
            givenTask(TaskStatus.IN_PROGRESS);

            StepVerifier.create(service.setSolution(TASK_ID, "Гото\uFFFDо"))
                    .verifyError(ValidationException.class);
            verify(taskService, never()).update(any());
        }

        @Test
        @DisplayName("Файл прикладывается, задача обновляется; путь в имени отбрасывается")
        void testAddFile() {
            givenTask(TaskStatus.IN_PROGRESS);

            StepVerifier.create(service.addFileArtifact(TASK_ID, "docs/sub/report.docx", "application/msword", new byte[]{1}))
                    .expectNextMatches(a -> a.getType() == TaskArtifactType.FILE && "report.docx".equals(a.getName())
                            && a.getSize() == 1L && "application/msword".equals(a.getContentType()))
                    .verifyComplete();

            verify(taskService).touch(TASK_ID);
        }

        @Test
        @DisplayName("Неизвестный тип содержимого заменяется на octet-stream")
        void testBadContentType() {
            givenTask(TaskStatus.IN_PROGRESS);

            StepVerifier.create(service.addFileArtifact(TASK_ID, "a.txt", "not a type", new byte[]{1}))
                    .expectNextMatches(a -> "application/octet-stream".equals(a.getContentType()))
                    .verifyComplete();
        }

        @Test
        @DisplayName("Недопустимый файл не сохраняется")
        void testInvalidFile() {
            StepVerifier.create(service.addFileArtifact(TASK_ID, "run.exe", null, new byte[]{1}))
                    .expectError(ValidationException.class).verify();
            verify(artifactService, never()).create(any());
        }

        @Test
        @DisplayName("Лимит вложений у задачи")
        void testLimit() {
            givenTask(TaskStatus.IN_PROGRESS);
            when(artifactService.findLightByTaskId(TASK_ID)).thenReturn(
                    Flux.range(0, 50).map(i -> TaskArtifactEntity.builder().build()));

            StepVerifier.create(service.addFileArtifact(TASK_ID, "a.txt", null, new byte[]{1}))
                    .expectError(ValidationException.class).verify();
        }

        @Test
        @DisplayName("Ссылка добавляется; без названия берётся адрес")
        void testAddLink() {
            givenTask(TaskStatus.IN_PROGRESS);

            StepVerifier.create(service.addLinkArtifact(TASK_ID, " https://example.com/x ", null))
                    .expectNextMatches(a -> a.getType() == TaskArtifactType.LINK
                            && "https://example.com/x".equals(a.getUrl()) && "https://example.com/x".equals(a.getName()))
                    .verifyComplete();
        }

        @Test
        @DisplayName("Опасная ссылка отклоняется")
        void testBadLink() {
            StepVerifier.create(service.addLinkArtifact(TASK_ID, "javascript:alert(1)", "x"))
                    .expectError(ValidationException.class).verify();
            verify(artifactService, never()).create(any());
        }

        @Test
        @DisplayName("Вложение к неизвестной задаче -> 404")
        void testNotFound() {
            givenNoTask();

            StepVerifier.create(service.addLinkArtifact(TASK_ID, "https://example.com/", null))
                    .expectError(NotFoundException.class).verify();
        }

        @Test
        @DisplayName("Удаление артефакта обновляет задачу")
        void testDelete() {
            givenTask(TaskStatus.IN_PROGRESS);
            UUID id = UUID.randomUUID();
            when(artifactService.deleteByIdAndTaskId(id, TASK_ID)).thenReturn(Mono.empty());

            StepVerifier.create(service.deleteArtifact(TASK_ID, id)).verifyComplete();

            verify(taskService).touch(TASK_ID);
        }

        @Test
        @DisplayName("Скачать можно только файл, не ссылку")
        void testDownloadLink() {
            TaskArtifactEntity link = TaskArtifactEntity.builder().type(TaskArtifactType.LINK).url("https://e.com").build();
            when(artifactService.getByIdAndTaskId(any(), any())).thenReturn(Mono.just(link));

            StepVerifier.create(service.getFileArtifact(TASK_ID, UUID.randomUUID()))
                    .expectError(ValidationException.class).verify();
        }

        @Test
        @DisplayName("Просмотр: pdf открывается, docx -> ошибка")
        void testViewable() {
            TaskArtifactEntity pdf = TaskArtifactEntity.builder().type(TaskArtifactType.FILE).name("a.pdf").build();
            TaskArtifactEntity docx = TaskArtifactEntity.builder().type(TaskArtifactType.FILE).name("a.docx").build();
            UUID pdfId = UUID.randomUUID();
            UUID docxId = UUID.randomUUID();
            when(artifactService.getByIdAndTaskId(pdfId, TASK_ID)).thenReturn(Mono.just(pdf));
            when(artifactService.getByIdAndTaskId(docxId, TASK_ID)).thenReturn(Mono.just(docx));

            StepVerifier.create(service.getViewableArtifact(TASK_ID, pdfId)).expectNext(pdf).verifyComplete();
            StepVerifier.create(service.getViewableArtifact(TASK_ID, docxId))
                    .expectError(ValidationException.class).verify();
        }

        @Test
        @DisplayName("Карточка содержит артефакты")
        void testGetTaskWithArtifacts() {
            givenTask(TaskStatus.DONE);
            when(questionService.findByTaskId(TASK_ID)).thenReturn(Flux.empty());
            when(artifactService.findLightByTaskId(TASK_ID)).thenReturn(Flux.just(TaskArtifactEntity.builder()
                    .type(TaskArtifactType.LINK).name("n").build()));

            StepVerifier.create(service.getTask(TASK_ID))
                    .expectNextMatches(d -> d.artifacts().size() == 1)
                    .verifyComplete();
        }
    }

    @Nested
    @DisplayName("Кандидаты диспетчера")
    class DispatchCandidates {

        private final Instant t0 = Instant.parse("2026-11-29T10:00:00Z");
        private final Instant now = t0.plusSeconds(3600);
        private final Set<TaskStatus> active = EnumSet.of(TaskStatus.BACKLOG, TaskStatus.ANALYSE, TaskStatus.IN_PROGRESS);
        private final RetryPolicy retry = new RetryPolicy(3, Duration.ofMinutes(1), Duration.ofMinutes(10));

        private TaskEntity candidate(TaskStatus status, Instant modified) {
            TaskEntity task = createTestTask(status);
            task.setId(UUID.randomUUID());
            task.setAiExecution(true);
            task.setCreateTime(t0);
            task.setLastModifyTime(modified);
            return task;
        }

        private LastRun lastRun(Instant finishedAt, AgentRunStatus status, int attempt) {
            return new LastRun(finishedAt, status, attempt, AgentRunKind.WORK);
        }

        private LastRun success(Instant finishedAt) {
            return lastRun(finishedAt, AgentRunStatus.SUCCESS, 1);
        }

        private List<DispatchCandidate> candidates(RetryPolicy policy, Map<UUID, LastRun> lastRuns, TaskEntity... tasks) {
            when(taskService.findAllLight(null)).thenReturn(Flux.just(tasks));
            return service.listDispatchCandidates(active, lastRuns, Map.of(), 10, policy, now).collectList().block();
        }

        private TaskEntity checkingWithAiCheck(Instant modified) {
            TaskEntity task = candidate(TaskStatus.CHECKING, modified);
            task.setAiCheck(true);
            return task;
        }

        private LastRun reviewRun(Instant finishedAt, AgentRunStatus status, int attempt) {
            return new LastRun(finishedAt, status, attempt, AgentRunKind.REVIEW);
        }

        private List<DispatchCandidate> reviewCandidates(Map<UUID, LastRun> lastRuns, Map<UUID, Long> rounds, TaskEntity... tasks) {
            when(taskService.findAllLight(null)).thenReturn(Flux.just(tasks));
            return service.listDispatchCandidates(active, lastRuns, rounds, 10, retry, now).collectList().block();
        }

        private List<TaskEntity> select(Map<UUID, LastRun> lastRuns, TaskEntity... tasks) {
            return candidates(retry, lastRuns, tasks).stream().map(DispatchCandidate::task).toList();
        }

        @Test
        @DisplayName("Задача без запусков — кандидат с первой попыткой")
        void testNeverRun() {
            TaskEntity task = candidate(TaskStatus.BACKLOG, t0);

            assertEquals(List.of(new DispatchCandidate(task, 1)), candidates(retry, Map.of(), task));
        }

        @Test
        @DisplayName("Задача изменена после последнего запуска — кандидат")
        void testModifiedAfterRun() {
            TaskEntity task = candidate(TaskStatus.IN_PROGRESS, t0.plusSeconds(60));

            assertEquals(List.of(task), select(Map.of(task.getId(), success(t0.plusSeconds(10))), task));
        }

        @Test
        @DisplayName("Задача не менялась после запуска (агент правил её во время работы) — не кандидат")
        void testNotModifiedSinceRun() {
            TaskEntity task = candidate(TaskStatus.IN_PROGRESS, t0.plusSeconds(5));

            assertTrue(select(Map.of(task.getId(), success(t0.plusSeconds(10))), task).isEmpty());
        }

        @Test
        @DisplayName("Изменение в тот же момент, что и завершение запуска — не кандидат")
        void testModifiedEqualsFinished() {
            TaskEntity task = candidate(TaskStatus.ANALYSE, t0.plusSeconds(10));

            assertTrue(select(Map.of(task.getId(), success(t0.plusSeconds(10))), task).isEmpty());
        }

        @Test
        @DisplayName("Нет времени изменения у задачи с прошлым запуском — не кандидат")
        void testNullLastModifyWithRun() {
            TaskEntity task = candidate(TaskStatus.ANALYSE, null);

            assertTrue(select(Map.of(task.getId(), success(t0)), task).isEmpty());
        }

        @Test
        @DisplayName("Статусы вне списка активных не берутся")
        void testWrongStatus() {
            TaskEntity checking = candidate(TaskStatus.CHECKING, t0);
            TaskEntity revision = candidate(TaskStatus.REVISION, t0);
            TaskEntity done = candidate(TaskStatus.DONE, t0);

            assertTrue(select(Map.of(), checking, revision, done).isEmpty());
        }

        @Test
        @DisplayName("Задачи с ручным исполнением не берутся")
        void testManualExcluded() {
            TaskEntity manual = candidate(TaskStatus.BACKLOG, t0);
            manual.setAiExecution(false);

            assertTrue(select(Map.of(), manual).isEmpty());
        }

        @Test
        @DisplayName("Проверка: задача в CHECKING с AI-Review после исполнителя — кандидат (попытка 1), хотя изменена до завершения запуска")
        void testReviewCandidateAfterExecutor() {
            TaskEntity task = checkingWithAiCheck(t0.plusSeconds(5));

            assertEquals(List.of(new DispatchCandidate(task, 1)),
                    reviewCandidates(Map.of(task.getId(), success(t0.plusSeconds(10))), Map.of(), task));
        }

        @Test
        @DisplayName("Проверка: задача без запусков в CHECKING с AI-Review — кандидат")
        void testReviewCandidateWithoutRuns() {
            TaskEntity task = checkingWithAiCheck(t0);

            assertEquals(List.of(new DispatchCandidate(task, 1)), reviewCandidates(Map.of(), Map.of(), task));
        }

        @Test
        @DisplayName("Проверки нет без AI-Review и при ручном исполнении")
        void testNoReviewWithoutAiCheckOrForManualExecution() {
            TaskEntity noCheck = candidate(TaskStatus.CHECKING, t0);
            TaskEntity manual = checkingWithAiCheck(t0);
            manual.setAiExecution(false);

            assertTrue(reviewCandidates(Map.of(), Map.of(), noCheck, manual).isEmpty());
        }

        @Test
        @DisplayName("Проверка завершилась (SUCCESS/STOPPED) без вердикта и задачу не меняли — нового запуска нет")
        void testNoReviewAfterFinishedReviewWithoutChange() {
            TaskEntity success = checkingWithAiCheck(t0.plusSeconds(5));
            TaskEntity stopped = checkingWithAiCheck(t0.plusSeconds(5));

            assertTrue(reviewCandidates(Map.of(
                    success.getId(), reviewRun(t0.plusSeconds(10), AgentRunStatus.SUCCESS, 1),
                    stopped.getId(), reviewRun(t0.plusSeconds(10), AgentRunStatus.STOPPED, 1)), Map.of(), success, stopped).isEmpty());
        }

        @Test
        @DisplayName("Задачу изменили (например, комментарий человека) после проверки — снова кандидат")
        void testReviewAgainAfterTaskChanged() {
            TaskEntity task = checkingWithAiCheck(t0.plusSeconds(60));

            assertEquals(List.of(task.getId()), reviewCandidates(
                    Map.of(task.getId(), reviewRun(t0.plusSeconds(10), AgentRunStatus.SUCCESS, 1)), Map.of(), task)
                    .stream().map(c -> c.task().getId()).toList());
        }

        @Test
        @DisplayName("Лимит кругов: 10 отказов — проверки нет, 9 — есть")
        void testReviewLimit() {
            TaskEntity task = checkingWithAiCheck(t0);

            assertTrue(reviewCandidates(Map.of(), Map.of(task.getId(), 10L), task).isEmpty());
            assertEquals(1, reviewCandidates(Map.of(), Map.of(task.getId(), 9L), task).size());
        }

        @Test
        @DisplayName("Сбой проверки повторяется после паузы, до паузы и после лимита попыток — нет")
        void testReviewRetryAfterFailed() {
            TaskEntity task = checkingWithAiCheck(t0.plusSeconds(5));

            assertEquals(List.of(new DispatchCandidate(task, 2)), reviewCandidates(
                    Map.of(task.getId(), reviewRun(now.minusSeconds(120), AgentRunStatus.FAILED, 1)), Map.of(), task));
            assertTrue(reviewCandidates(
                    Map.of(task.getId(), reviewRun(now.minusSeconds(10), AgentRunStatus.FAILED, 1)), Map.of(), task).isEmpty());
            assertTrue(reviewCandidates(
                    Map.of(task.getId(), reviewRun(now.minusSeconds(3000), AgentRunStatus.FAILED, 3)), Map.of(), task).isEmpty());
        }

        @Test
        @DisplayName("После отказа AI-Reviewer задача в ANALYSE снова кандидат исполнителя, хотя не менялась после запуска")
        void testExecutorAfterRejectedReview() {
            TaskEntity task = candidate(TaskStatus.ANALYSE, t0.plusSeconds(5));
            task.setAiCheck(true);

            assertEquals(List.of(new DispatchCandidate(task, 1)), reviewCandidates(
                    Map.of(task.getId(), reviewRun(t0.plusSeconds(10), AgentRunStatus.SUCCESS, 1)), Map.of(), task));
        }

        @Test
        @DisplayName("Сбойный запуск AI-Reviewer не повторяется как исполнитель")
        void testFailedReviewNotRetriedAsExecutor() {
            TaskEntity task = candidate(TaskStatus.ANALYSE, t0.plusSeconds(5));

            assertTrue(reviewCandidates(
                    Map.of(task.getId(), reviewRun(now.minusSeconds(3000), AgentRunStatus.FAILED, 1)), Map.of(), task).isEmpty());
        }

        @Test
        @DisplayName("Задача CHECKING с AI-Review, даже если CHECKING в active-statuses, попадает в кандидаты один раз")
        void testCheckingInActiveStatusesCountedOnce() {
            TaskEntity task = checkingWithAiCheck(t0);
            when(taskService.findAllLight(null)).thenReturn(Flux.just(task));

            List<DispatchCandidate> result = service.listDispatchCandidates(
                    EnumSet.of(TaskStatus.CHECKING), Map.of(), Map.of(), 10, retry, now).collectList().block();

            assertEquals(1, result.size());
        }

        @Test
        @DisplayName("Порядок: срок раньше — раньше, без срока — в конце, затем время создания")
        void testOrder() {
            TaskEntity noDueOld = candidate(TaskStatus.BACKLOG, t0);
            noDueOld.setCreateTime(t0.minusSeconds(100));
            TaskEntity noDueNew = candidate(TaskStatus.BACKLOG, t0);
            TaskEntity dueLate = candidate(TaskStatus.BACKLOG, t0);
            dueLate.setDueDate(t0.plusSeconds(3600));
            TaskEntity dueSoonNew = candidate(TaskStatus.BACKLOG, t0);
            dueSoonNew.setDueDate(t0.plusSeconds(60));
            dueSoonNew.setCreateTime(t0.plusSeconds(5));
            TaskEntity dueSoonOld = candidate(TaskStatus.BACKLOG, t0);
            dueSoonOld.setDueDate(t0.plusSeconds(60));

            assertEquals(List.of(dueSoonOld, dueSoonNew, dueLate, noDueOld, noDueNew),
                    select(Map.of(), noDueNew, dueLate, noDueOld, dueSoonNew, dueSoonOld));
        }

        @Test
        @DisplayName("Ответ человека на вопрос возвращает задачу из REVISION в кандидаты с первой попыткой")
        void testAnswerReturnsTaskToCandidates() {
            TaskEntity task = candidate(TaskStatus.REVISION, t0.plusSeconds(5));
            Map<UUID, LastRun> runs = Map.of(task.getId(), success(t0.plusSeconds(10)));
            assertTrue(select(runs, task).isEmpty());

            task.setStatus(TaskStatus.IN_PROGRESS);
            task.setLastModifyTime(t0.plusSeconds(60));

            assertEquals(List.of(new DispatchCandidate(task, 1)), candidates(retry, runs, task));
        }

        @Nested
        @DisplayName("Повтор сбойных запусков")
        class Retries {

            private TaskEntity unchanged() {
                return candidate(TaskStatus.IN_PROGRESS, t0);
            }

            @Test
            @DisplayName("Пауза прошла — повтор со следующей попыткой")
            void testRetryAfterBackoff() {
                TaskEntity task = unchanged();
                Map<UUID, LastRun> runs = Map.of(task.getId(), lastRun(now.minusSeconds(120), AgentRunStatus.FAILED, 1));

                assertEquals(List.of(new DispatchCandidate(task, 2)), candidates(retry, runs, task));
            }

            @Test
            @DisplayName("Пауза растёт: после второй попытки нужно 2 минуты")
            void testBackoffGrows() {
                TaskEntity task = unchanged();

                assertTrue(candidates(retry, Map.of(task.getId(), lastRun(now.minusSeconds(90), AgentRunStatus.FAILED, 2)),
                        task).isEmpty());
                assertEquals(List.of(new DispatchCandidate(task, 3)), candidates(retry,
                        Map.of(task.getId(), lastRun(now.minusSeconds(120), AgentRunStatus.FAILED, 2)), task));
            }

            @Test
            @DisplayName("Пауза не прошла — не кандидат")
            void testNoRetryBeforeBackoff() {
                TaskEntity task = unchanged();

                assertTrue(candidates(retry, Map.of(task.getId(),
                        lastRun(now.minusSeconds(30), AgentRunStatus.FAILED, 1)), task).isEmpty());
            }

            @Test
            @DisplayName("Лимит попыток исчерпан — не кандидат")
            void testNoRetryWhenLimitReached() {
                TaskEntity task = unchanged();

                assertTrue(candidates(retry, Map.of(task.getId(),
                        lastRun(now.minus(Duration.ofHours(1)), AgentRunStatus.FAILED, 3)), task).isEmpty());
            }

            @Test
            @DisplayName("Задачу изменили после сбоя — счётчик сбрасывается")
            void testChangedTaskResetsAttempt() {
                TaskEntity task = candidate(TaskStatus.IN_PROGRESS, t0.plusSeconds(3000));
                Map<UUID, LastRun> runs = Map.of(task.getId(), lastRun(t0.plusSeconds(2000), AgentRunStatus.FAILED, 3));

                assertEquals(List.of(new DispatchCandidate(task, 1)), candidates(retry, runs, task));
            }

            @Test
            @DisplayName("Остановленный и успешный запуск не повторяются")
            void testNoRetryAfterStoppedOrSuccess() {
                TaskEntity stopped = unchanged();
                TaskEntity done = unchanged();
                Map<UUID, LastRun> runs = Map.of(
                        stopped.getId(), lastRun(now.minus(Duration.ofHours(1)), AgentRunStatus.STOPPED, 1),
                        done.getId(), lastRun(now.minus(Duration.ofHours(1)), AgentRunStatus.SUCCESS, 1));

                assertTrue(candidates(retry, runs, stopped, done).isEmpty());
            }

            @Test
            @DisplayName("Задача в неактивном статусе или с Manual после сбоя не повторяется")
            void testNoRetryForNonActiveOrManual() {
                TaskEntity checking = candidate(TaskStatus.CHECKING, t0);
                TaskEntity revision = candidate(TaskStatus.REVISION, t0);
                TaskEntity done = candidate(TaskStatus.DONE, t0);
                TaskEntity manual = unchanged();
                manual.setAiExecution(false);
                LastRun failed = lastRun(now.minus(Duration.ofHours(1)), AgentRunStatus.FAILED, 1);
                Map<UUID, LastRun> runs = Map.of(checking.getId(), failed, revision.getId(), failed,
                        done.getId(), failed, manual.getId(), failed);

                assertTrue(candidates(retry, runs, checking, revision, done, manual).isEmpty());
            }

            @Test
            @DisplayName("max-attempts = 1 — повтор выключен")
            void testMaxAttemptsOneDisablesRetry() {
                TaskEntity task = unchanged();
                RetryPolicy off = new RetryPolicy(1, Duration.ofMinutes(1), Duration.ofMinutes(10));

                assertTrue(candidates(off, Map.of(task.getId(),
                        lastRun(now.minus(Duration.ofHours(1)), AgentRunStatus.FAILED, 1)), task).isEmpty());
            }
        }
    }
}
