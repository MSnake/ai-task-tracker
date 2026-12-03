package com.tgu.tasktracker.service;

/**
 * Источник действия над задачей: человек (UI/REST), ИИ-агент (MCP) или AI-Reviewer.
 */
public enum ActorType {
    HUMAN,
    AGENT,
    /** Агент AI-Reviewer, завершающий проверку (только внутри submit_review). */
    REVIEWER
}
