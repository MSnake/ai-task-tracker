package com.tgu.tasktracker.mcp;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import com.tgu.tasktracker.dao.model.entity.TaskEntity;
import com.tgu.tasktracker.dao.model.entity.TaskQuestionEntity;
import com.tgu.tasktracker.dao.model.type.TaskStatus;
import com.tgu.tasktracker.mapper.entity.TaskEntityMapper;
import com.tgu.tasktracker.mapper.entity.TaskArtifactEntityMapper;
import com.tgu.tasktracker.mapper.entity.TaskQuestionEntityMapper;
import com.tgu.tasktracker.mapper.function.TaskResultMapper;
import com.tgu.tasktracker.model.response.TaskArtifactResponseDto;
import com.tgu.tasktracker.model.response.TaskQuestionResponseDto;
import com.tgu.tasktracker.model.response.TaskResponseDto;
import com.tgu.tasktracker.service.ActorType;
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

    private static final String QUESTION_FLOW = " Question flow: (1) when you have a question, call ask_question right away - "
            + "the task is moved to REVISION automatically and the question is stored for the human; "
            + "(2) ask the human in the console as well; "
            + "(3) call wait_for_answer repeatedly until it returns answered=true - the human may answer either in the "
            + "task on the board or in the console (then call record_answer with the answer); "
            + "(4) when answered, move the task back to your working status with move_task and continue. "
            + "Tasks with manual execution (aiExecution=false) must not be taken by agents.";

    private static final int DEFAULT_WAIT_SECONDS = 30;
    private static final int MAX_WAIT_SECONDS = 50;

    private final TaskBoardService boardService;
    private final TaskEntityMapper taskMapper;
    private final TaskQuestionEntityMapper questionMapper;
    private final TaskArtifactEntityMapper artifactMapper;
    private final TaskResultMapper resultMapper;

    /**
     * Результат постановки вопроса.
     */
    public record AskQuestionResult(UUID questionId, TaskQuestionResponseDto question) {
    }

    /**
     * Результат ожидания ответа.
     */
    public record WaitAnswerResult(boolean answered, TaskQuestionResponseDto question) {
    }

    @Tool(name = "list_tasks", description = "List tasks of the kanban board with question counters. "
            + "Optional filters: status (BACKLOG, ANALYSE, IN_PROGRESS, CHECKING, DONE, REVISION) and workspaceCode (e.g. TEAM). "
            + "Every task has a key like TEAM-1 that can be used instead of the UUID in all tools.")
    public List<TaskResponseDto> listTasks(
            @ToolParam(description = "Optional status filter", required = false) String status,
            @ToolParam(description = "Optional workspace code filter, e.g. TEAM", required = false) String workspaceCode) {
        TaskStatus parsed = ParseUtils.parseStatus(status);
        return awaitList(boardService.listTasks(parsed, workspaceCode).map(resultMapper::summaryToResponseDto));
    }

    @Tool(name = "get_task", description = "Get a task with its full question-answer journal. "
            + "Call it at the start of work and after the human restarts you, to see human clarifications.")
    public TaskResponseDto getTask(@ToolParam(description = "Task UUID or key like TEAM-1") String taskId) {
        UUID id = resolveId(taskId);
        return await(boardService.getTask(id).map(resultMapper::detailsToResponseDto));
    }

    @Tool(name = "create_task", description = "Create a task in BACKLOG in the workspace with the given code (e.g. TEAM); "
            + "the task gets a key like TEAM-7. If aiExecution is omitted, the workspace default is used (a task with manual execution, aiExecution=false, cannot be "
            + "worked on by agents, but you may change aiExecution of tasks you created with update_task). "
            + "dueDate is optional: yyyy-MM-dd or ISO-8601 instant.")
    public TaskResponseDto createTask(
            @ToolParam(description = "Workspace code, e.g. TEAM") String workspaceCode,
            @ToolParam(description = "Task title, up to 200 characters") String title,
            @ToolParam(description = "What has to be done", required = false) String description,
            @ToolParam(description = "Optional deadline, yyyy-MM-dd", required = false) String dueDate,
            @ToolParam(description = "Optional AI execution flag (false = manual execution); default is the workspace setting", required = false) Boolean aiExecution) {
        TaskEntity task = TaskEntity.builder()
                .title(title).description(description).dueDate(ParseUtils.parseDueDate(dueDate)).aiExecution(aiExecution).build();
        return await(boardService.createTaskInWorkspace(workspaceCode, task, ActorType.AGENT).map(taskMapper::entityToResponseDto));
    }

    @Tool(name = "update_task", description = "Update title, description or deadline of a task (not allowed for tasks with manual execution). "
            + "Only provided parameters are changed. The aiExecution flag can be changed only on tasks created by an agent "
            + "(create_task); on other tasks it fails.")
    public TaskResponseDto updateTask(
            @ToolParam(description = "Task UUID or key like TEAM-1") String taskId,
            @ToolParam(description = "New title", required = false) String title,
            @ToolParam(description = "New description", required = false) String description,
            @ToolParam(description = "New deadline, yyyy-MM-dd", required = false) String dueDate,
            @ToolParam(description = "New AI execution flag (only for tasks created by an agent)", required = false) Boolean aiExecution) {
        UUID id = resolveId(taskId);
        return await(boardService.updateTaskByAgent(id, title, description, ParseUtils.parseDueDate(dueDate), aiExecution)
                .map(taskMapper::entityToResponseDto));
    }

    @Tool(name = "set_solution", description = "Write the solution (result) of a task as Markdown text; it is shown "
            + "in the task card section 'Solution'. Replaces the previous text; empty text clears it. "
            + "Not allowed for tasks with manual execution.")
    public TaskResponseDto setSolution(
            @ToolParam(description = "Task UUID or key like TEAM-1") String taskId,
            @ToolParam(description = "Solution text in Markdown") String markdown) {
        UUID id = resolveId(taskId);
        return await(boardService.getTaskForExecutor(id).then(boardService.setSolution(id, markdown))
                .map(taskMapper::entityToResponseDto));
    }

    @Tool(name = "add_link", description = "Attach a link to a web resource (http/https) to the task as an artifact. "
            + "Not allowed for tasks with manual execution.")
    public TaskArtifactResponseDto addLink(
            @ToolParam(description = "Task UUID or key like TEAM-1") String taskId,
            @ToolParam(description = "Absolute http or https URL") String url,
            @ToolParam(description = "Link title, defaults to the URL", required = false) String name) {
        UUID id = resolveId(taskId);
        return await(boardService.getTaskForExecutor(id).then(boardService.addLinkArtifact(id, url, name))
                .map(artifactMapper::entityToResponseDto));
    }

    @Tool(name = "add_artifact", description = "Attach a file (document or image) to the task as an artifact. "
            + "Allowed extensions: txt, md, json, csv, xml, yaml, pdf, doc(x), xls(x), ppt(x), zip, jpg, png, gif, "
            + "webp, svg and similar; up to 10 MB. Pass text files with encoding 'text' (default) and binary "
            + "files as base64. Not allowed for tasks with manual execution.")
    public TaskArtifactResponseDto addArtifact(
            @ToolParam(description = "Task UUID or key like TEAM-1") String taskId,
            @ToolParam(description = "File name with extension, e.g. report.md") String fileName,
            @ToolParam(description = "File content: plain text or base64") String content,
            @ToolParam(description = "'text' (default) or 'base64'", required = false) String encoding) {
        UUID id = resolveId(taskId);
        byte[] data = ParseUtils.decodeContent(content, encoding);
        return await(boardService.getTaskForExecutor(id)
                .then(boardService.addFileArtifact(id, fileName, null, data))
                .map(artifactMapper::entityToResponseDto));
    }

    @Tool(name = "move_task", description = "Move a task to a status: BACKLOG, ANALYSE, IN_PROGRESS, CHECKING, REVISION. "
            + "Agents can NOT move a task to DONE (the call fails): only a human does that, move the finished task to CHECKING. "
            + "Skipping stages is allowed. Do not move tasks with manual execution. ask_question moves the task to REVISION by itself.")
    public TaskResponseDto moveTask(
            @ToolParam(description = "Task UUID or key like TEAM-1") String taskId,
            @ToolParam(description = "Target status") String status) {
        UUID id = resolveId(taskId);
        TaskStatus parsed = ParseUtils.parseStatus(status);
        return await(boardService.getTaskForAgent(id).then(boardService.changeStatus(id, parsed, ActorType.AGENT)).map(taskMapper::entityToResponseDto));
    }

    @Tool(name = "submit_review", description = "For AI-Reviewer only: finish the review of a task in CHECKING. "
            + "approved=true means no remarks: the task gets the comment 'Проведена проверка агентом. Замечаний нет' and moves to DONE. "
            + "approved=false requires comment with the list of remarks: it is saved as a comment and the task returns to ANALYSE. "
            + "Works only during the review run of this task; do not change the task or its solution while reviewing.")
    public TaskResponseDto submitReview(
            @ToolParam(description = "Task UUID or key like TEAM-1") String taskId,
            @ToolParam(description = "true - no remarks, false - there are remarks") Boolean approved,
            @ToolParam(description = "Remarks (required when approved=false); optional note when approved=true", required = false) String comment) {
        UUID id = resolveId(taskId);
        return await(boardService.submitReview(id, Boolean.TRUE.equals(approved), comment).map(taskMapper::entityToResponseDto));
    }

    @Tool(name = "ask_question", description = "Record a question of the agent to the human and move the task to REVISION. Returns questionId."
            + QUESTION_FLOW)
    public AskQuestionResult askQuestion(
            @ToolParam(description = "Task UUID or key like TEAM-1") String taskId,
            @ToolParam(description = "Question text, the same as asked in the console") String text) {
        UUID id = resolveId(taskId);
        TaskQuestionEntity question = TaskQuestionEntity.builder().text(text).build();
        TaskQuestionResponseDto dto = await(boardService.getTaskForAgent(id).then(boardService.addQuestion(id, question))
                .map(questionMapper::entityToResponseDto));
        return new AskQuestionResult(dto.getId(), dto);
    }

    @Tool(name = "record_answer", description = "Record the human's answer received in the console for a previously "
            + "recorded question." + QUESTION_FLOW)
    public TaskQuestionResponseDto recordAnswer(
            @ToolParam(description = "Task UUID or key like TEAM-1") String taskId,
            @ToolParam(description = "Question UUID returned by ask_question") String questionId,
            @ToolParam(description = "Answer text of the human") String answer) {
        UUID id = resolveId(taskId);
        UUID qid = ParseUtils.parseUuid(questionId, "questionId");
        return await(boardService.getTaskForAgent(id).then(boardService.setAnswer(id, qid, answer)).map(questionMapper::entityToResponseDto));
    }

    @Tool(name = "wait_for_answer", description = "Wait until the human answers a question (in the board or via record_answer). "
            + "Returns answered=true with the answer, or answered=false after the timeout - then call it again."
            + QUESTION_FLOW)
    public WaitAnswerResult waitForAnswer(
            @ToolParam(description = "Task UUID or key like TEAM-1") String taskId,
            @ToolParam(description = "Question UUID returned by ask_question") String questionId,
            @ToolParam(description = "Max seconds to wait, 1-" + MAX_WAIT_SECONDS + ", default 30", required = false)
            Integer timeoutSeconds) {
        UUID id = resolveId(taskId);
        UUID qid = ParseUtils.parseUuid(questionId, "questionId");
        int seconds = Math.max(1, Math.min(timeoutSeconds == null ? DEFAULT_WAIT_SECONDS : timeoutSeconds, MAX_WAIT_SECONDS));
        TaskQuestionResponseDto answered = boardService.awaitAnswer(id, qid, Duration.ofSeconds(seconds))
                .map(questionMapper::entityToResponseDto).block();
        return new WaitAnswerResult(answered != null, answered);
    }

    @Tool(name = "get_unanswered_questions", description = "List questions of a task that have no answer yet.")
    public List<TaskQuestionResponseDto> getUnansweredQuestions(@ToolParam(description = "Task UUID or key like TEAM-1") String taskId) {
        UUID id = resolveId(taskId);
        return awaitList(boardService.getUnansweredQuestions(id).map(questionMapper::entityToResponseDto));
    }

    private UUID resolveId(String taskIdOrKey) {
        return ParseUtils.isUuid(taskIdOrKey)
                ? UUID.fromString(taskIdOrKey.trim())
                : await(boardService.resolveTaskId(taskIdOrKey));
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
