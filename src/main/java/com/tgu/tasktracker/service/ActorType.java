package com.tgu.tasktracker.service;

/**
 * Источник действия над задачей: человек (UI/REST) или ИИ-агент (MCP).
 */
public enum ActorType {
    HUMAN,
    AGENT
}
