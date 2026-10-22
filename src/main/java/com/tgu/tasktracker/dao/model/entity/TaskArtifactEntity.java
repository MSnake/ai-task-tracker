package com.tgu.tasktracker.dao.model.entity;

import java.util.UUID;

import com.tgu.tasktracker.dao.model.type.TaskArtifactType;

import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/**
 * Артефакт выполнения задачи: файл или ссылка на web-ресурс.
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@Table("task_artifact")
public class TaskArtifactEntity extends BaseEntity {

    /** Поле БД - task_id. */
    @Column("task_id")
    private UUID taskId;

    /** Поле БД - type. */
    @Column("type")
    private TaskArtifactType type;

    /** Поле БД - name. */
    @Column("name")
    private String name;

    /** Поле БД - content_type. */
    @Column("content_type")
    private String contentType;

    /** Поле БД - size. */
    @Column("size")
    private Long size;

    /** Поле БД - data. Не заполняется в запросах списка. */
    @Column("data")
    private byte[] data;

    /** Поле БД - url. */
    @Column("url")
    private String url;
}
