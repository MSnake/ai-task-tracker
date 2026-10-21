package com.tgu.tasktracker.mcp;

import java.util.List;
import java.util.UUID;

import com.tgu.tasktracker.dao.model.entity.TaskEntity;
import com.tgu.tasktracker.dao.model.entity.TaskQuestionEntity;
import com.tgu.tasktracker.dao.model.type.TaskStatus;
import com.tgu.tasktracker.mapper.entity.TaskEntityMapper;
import com.tgu.tasktracker.mapper.entity.TaskQuestionEntityMapper;
import com.tgu.tasktracker.mapper.function.TaskResultMapper;
import com.tgu.tasktracker.model.response.TaskQuestionResponseDto;
import com.tgu.tasktracker.model.response.TaskResponseDto;
import com.tgu.tasktracker.service.TaskBoardService;
import com.tgu.tasktracker.utils.ParseUtils;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * MCP-инструменты для ИИ-агентов. Делегируют те же сервисы, что и REST.
 * <p>
 * Spring AI вызывает {@code @Tool}-методы синхронно на выделенном потоке {@code boundedElastic}
 * (не на потоках Netty), поэтому ожидание результата реактивной цепочки допустимо только здесь,
 * на границе MCP, и только в методах {@link #await(Mono)} / {@link #awaitList(Flux)}.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TaskMcpTools {

    private static final String QUESTION_FLOW = " Question flow: (1) ask the human in the console and call ask_question; "
            + "(2) when the human answers in the console call record_answer; "
            + "(3) if there is no answer within 1 hour call move_task(taskId, REVISION) and leave the question unanswered; "
            + "(4) after the human clarifies, read get_task to see the answers.";

    private final TaskBoardService boardService;
    private final TaskEntityMapper taskMapper;
    private final TaskQuestionEntityMapper questionMapper;
    private final TaskResultMapper resultMapper;

    /**
     * Результат постановки вопроса.
     */
    public record AskQuestionResult(UUID questionId, TaskQuestionResponseDto question) {
    }

    @Tool(name = "list_tasks", description = "List tasks of the kanban board with question counters. "
            + "Optional status filter: BACKLOG, ANALYSE, DEVELOP, CHECKING, DONE, REVISION.")
    public List<TaskResponseDto> listTasks(
            @ToolParam(description = "Optional status filter", required = false) String status) {
        TaskStatus parsed = ParseUtils.parseStatus(status);
        return awaitList(boardService.listTasks(parsed).map(resultMapper::summaryToResponseDto));
    }

    @Tool(name = "get_task", description = "Get a task with its full question-answer journal. "
            + "Call it at the start of work and after the human restarts you, to see human clarifications.")
    public TaskResponseDto getTask(@ToolParam(description = "Task UUID") String taskId) {
        UUID id = ParseUtils.parseUuid(taskId, "taskId");
        return await(boardService.getTask(id).map(resultMapper::detailsToResponseDto));
    }

    @Tool(name = "create_task", description = "Create a task in BACKLOG. dueDate is optional: yyyy-MM-dd or ISO-8601 instant.")
    public TaskResponseDto createTask(
            @ToolParam(description = "Task title, up to 200 characters") String title,
            @ToolParam(description = "What has to be done", required = false) String description,
            @ToolParam(description = "Optional deadline, yyyy-MM-dd", required = false) String dueDate) {
        TaskEntity task = TaskEntity.builder()
                .title(title).description(description).dueDate(ParseUtils.parseDueDate(dueDate)).build();
        return await(boardService.createTask(task).map(taskMapper::entityToResponseDto));
    }

    @Tool(name = "update_task", description = "Update title, description or deadline of a task. "
            + "Only provided parameters are changed.")
    public TaskResponseDto updateTask(
            @ToolParam(description = "Task UUID") String taskId,
            @ToolParam(description = "New title", required = false) String title,
            @ToolParam(description = "New description", required = false) String description,
            @ToolParam(description = "New deadline, yyyy-MM-dd", required = false) String dueDate) {
        UUID id = ParseUtils.parseUuid(taskId, "taskId");
        return await(boardService.patchTask(id, title, description, ParseUtils.parseDueDate(dueDate))
                .map(taskMapper::entityToResponseDto));
    }

    @Tool(name = "move_task", description = "Move a task to any status: BACKLOG, ANALYSE, DEVELOP, CHECKING, DONE, REVISION. "
            + "Skipping stages is allowed. Use REVISION when the human has not answered your question within 1 hour.")
    public TaskResponseDto moveTask(
            @ToolParam(description = "Task UUID") String taskId,
            @ToolParam(description = "Target status") String status) {
        UUID id = ParseUtils.parseUuid(taskId, "taskId");
        TaskStatus parsed = ParseUtils.parseStatus(status);
        return await(boardService.changeStatus(id, parsed).map(taskMapper::entityToResponseDto));
    }

    @Tool(name = "ask_question", description = "Record a question of the agent to the human. Returns questionId."
            + QUESTION_FLOW)
    public AskQuestionResult askQuestion(
            @ToolParam(description = "Task UUID") String taskId,
            @ToolParam(description = "Question text, the same as asked in the console") String text) {
        UUID id = ParseUtils.parseUuid(taskId, "taskId");
        TaskQuestionEntity question = TaskQuestionEntity.builder().text(text).build();
        TaskQuestionResponseDto dto = await(boardService.addQuestion(id, question)
                .map(questionMapper::entityToResponseDto));
        return new AskQuestionResult(dto.getId(), dto);
    }

    @Tool(name = "record_answer", description = "Record the human's answer received in the console for a previously "
            + "recorded question." + QUESTION_FLOW)
    public TaskQuestionResponseDto recordAnswer(
            @ToolParam(description = "Task UUID") String taskId,
            @ToolParam(description = "Question UUID returned by ask_question") String questionId,
            @ToolParam(description = "Answer text of the human") String answer) {
        UUID id = ParseUtils.parseUuid(taskId, "taskId");
        UUID qid = ParseUtils.parseUuid(questionId, "questionId");
        return await(boardService.setAnswer(id, qid, answer).map(questionMapper::entityToResponseDto));
    }

    @Tool(name = "get_unanswered_questions", description = "List questions of a task that have no answer yet.")
    public List<TaskQuestionResponseDto> getUnansweredQuestions(@ToolParam(description = "Task UUID") String taskId) {
        UUID id = ParseUtils.parseUuid(taskId, "taskId");
        return awaitList(boardService.getUnansweredQuestions(id).map(questionMapper::entityToResponseDto));
    }

    private <T> T await(Mono<T> mono) {
        T result = mono.block();
        if (result == null) {
            throw new IllegalStateException("Empty result");
        }
        return result;
    }

    private <T> List<T> awaitList(Flux<T> flux) {
        List<T> result = flux.collectList().block();
        return result == null ? List.of() : result;
    }
}
