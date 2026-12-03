package com.tgu.tasktracker.dao.model.type;

/**
 * Вид комментария к задаче.
 */
public enum TaskCommentKind {
    /** Обычный комментарий человека. */
    COMMENT,
    /** Вердикт AI-Reviewer: замечаний нет. */
    REVIEW_OK,
    /** Вердикт AI-Reviewer: есть замечания. */
    REVIEW_REJECTED
}
