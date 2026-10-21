package com.example.calculator.config.database;

import java.time.Instant;
import java.util.Objects;

import com.example.calculator.dao.model.entity.BaseEntity;
import com.example.calculator.utils.ContextUtil;

import org.reactivestreams.Publisher;
import org.springframework.data.r2dbc.mapping.event.BeforeConvertCallback;
import org.springframework.data.relational.core.sql.SqlIdentifier;
import org.springframework.stereotype.Component;

import reactor.core.publisher.Mono;

/**
 * Заполняет аудит-поля сущности значениями из Reactor Context.
 */
@Component
public class AuditingEntityCallback implements BeforeConvertCallback<BaseEntity> {

    @Override
    public Publisher<BaseEntity> onBeforeConvert(BaseEntity entity, SqlIdentifier table) {
        return Mono.deferContextual(ctx -> {
            String user = ContextUtil.getUser(ctx);
            Instant now = Instant.now();
            if (Objects.isNull(entity.getCreateTime())) {
                entity.setCreateTime(now);
                entity.setCreateUser(user);
            }
            entity.setLastModifyTime(now);
            entity.setLastModifyUser(user);
            return Mono.just(entity);
        });
    }
}
