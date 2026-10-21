package com.tgu.tasktracker.dao.model.entity;

import java.time.Instant;
import java.util.UUID;

import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/**
 * Вопрос агента к человеку и ответ на него.
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@Table("task_question")
public class TaskQuestionEntity extends BaseEntity {

    /** Поле БД - task_id. */
    @Column("task_id")
    private UUID taskId;

    /** Поле БД - text. */
    @Column("text")
    private String text;

    /** Поле БД - answer. */
    @Column("answer")
    private String answer;

    /** Поле БД - answer_time. */
    @Column("answer_time")
    private Instant answerTime;
}
