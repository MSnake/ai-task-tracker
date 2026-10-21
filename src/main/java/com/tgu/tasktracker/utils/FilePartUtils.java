package com.tgu.tasktracker.utils;

import com.tgu.tasktracker.exception.ValidationException;

import org.springframework.core.io.buffer.DataBufferLimitException;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.http.MediaType;
import org.springframework.http.codec.multipart.FilePart;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import reactor.core.publisher.Mono;

/**
 * Чтение загруженных файлов.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class FilePartUtils {

    /**
     * Читает содержимое файла в память; если оно превышает {@code maxSize} байт — {@link ValidationException}.
     */
    public static Mono<byte[]> readBytes(FilePart file, int maxSize) {
        return DataBufferUtils.join(file.content(), maxSize + 1)
                .map(buffer -> {
                    try {
                        byte[] bytes = new byte[buffer.readableByteCount()];
                        buffer.read(bytes);
                        return bytes;
                    } finally {
                        DataBufferUtils.release(buffer);
                    }
                })
                .onErrorMap(DataBufferLimitException.class, e -> new ValidationException(
                        "Uploaded file exceeds " + maxSize + " bytes", "Размер файла превышает допустимый"))
                .defaultIfEmpty(new byte[0]);
    }

    /**
     * Тип содержимого файла без параметров (например, {@code image/png}); {@code null}, если не указан.
     */
    public static String contentType(FilePart file) {
        MediaType type = file.headers().getContentType();
        return type == null ? null : type.getType() + "/" + type.getSubtype();
    }
}
