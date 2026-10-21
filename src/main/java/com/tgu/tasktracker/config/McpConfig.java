package com.tgu.tasktracker.config;

import com.tgu.tasktracker.mcp.TaskMcpTools;

import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Регистрация MCP-инструментов трекера.
 */
@Configuration
public class McpConfig {

    @Bean
    public ToolCallbackProvider taskToolCallbackProvider(TaskMcpTools taskMcpTools) {
        return MethodToolCallbackProvider.builder().toolObjects(taskMcpTools).build();
    }
}
