package com.tgu.tasktracker.dao.model.entity;

import java.util.UUID;

import com.tgu.tasktracker.dao.model.type.TaskCommentAuthorType;
import com.tgu.tasktracker.dao.model.type.TaskCommentKind;

import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/**
 * Комментарий к задаче: человека или вердикт AI-Reviewer.
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@Table("task_comment")
public class TaskCommentEntity extends BaseEntity {

    /** Поле БД - task_id. */
    @Column("task_id")
    private UUID taskId;

    /** Поле БД - author_type. */
    @Column("author_type")
    private TaskCommentAuthorType authorType;

    /** Поле БД - kind. */
    @Column("kind")
    private TaskCommentKind kind;

    /** Поле БД - text. */
    @Column("text")
    private String text;
}
