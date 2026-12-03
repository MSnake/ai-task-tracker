package com.tgu.tasktracker.config.database;

import java.util.List;

import com.tgu.tasktracker.dao.converter.AgentRunKindToStringConverter;
import com.tgu.tasktracker.dao.converter.AgentRunStatusToStringConverter;
import com.tgu.tasktracker.dao.converter.InstantToLongConverter;
import com.tgu.tasktracker.dao.converter.LongToInstantConverter;
import com.tgu.tasktracker.dao.converter.StringToAgentRunKindConverter;
import com.tgu.tasktracker.dao.converter.StringToAgentRunStatusConverter;
import com.tgu.tasktracker.dao.converter.StringToTaskArtifactTypeConverter;
import com.tgu.tasktracker.dao.converter.StringToTaskCommentAuthorTypeConverter;
import com.tgu.tasktracker.dao.converter.StringToTaskCommentKindConverter;
import com.tgu.tasktracker.dao.converter.StringToTaskIconTypeConverter;
import com.tgu.tasktracker.dao.converter.StringToTaskStatusConverter;
import com.tgu.tasktracker.dao.converter.TaskArtifactTypeToStringConverter;
import com.tgu.tasktracker.dao.converter.TaskCommentAuthorTypeToStringConverter;
import com.tgu.tasktracker.dao.converter.TaskCommentKindToStringConverter;
import com.tgu.tasktracker.dao.converter.TaskIconTypeToStringConverter;
import com.tgu.tasktracker.dao.converter.TaskStatusToStringConverter;

import io.r2dbc.spi.ConnectionFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.r2dbc.convert.R2dbcCustomConversions;
import org.springframework.data.r2dbc.dialect.DialectResolver;

/**
 * Конфигурация R2DBC: пользовательские конвертеры.
 */
@Configuration
public class DatabaseConfig {

    @Bean
    public R2dbcCustomConversions r2dbcCustomConversions(ConnectionFactory connectionFactory) {
        return R2dbcCustomConversions.of(DialectResolver.getDialect(connectionFactory), List.of(
                new TaskStatusToStringConverter(),
                new StringToTaskStatusConverter(),
                new AgentRunKindToStringConverter(),
                new StringToAgentRunKindConverter(),
                new AgentRunStatusToStringConverter(),
                new StringToAgentRunStatusConverter(),
                new TaskArtifactTypeToStringConverter(),
                new StringToTaskArtifactTypeConverter(),
                new TaskCommentAuthorTypeToStringConverter(),
                new StringToTaskCommentAuthorTypeConverter(),
                new TaskCommentKindToStringConverter(),
                new StringToTaskCommentKindConverter(),
                new TaskIconTypeToStringConverter(),
                new StringToTaskIconTypeConverter(),
                new InstantToLongConverter(),
                new LongToInstantConverter()));
    }
}
