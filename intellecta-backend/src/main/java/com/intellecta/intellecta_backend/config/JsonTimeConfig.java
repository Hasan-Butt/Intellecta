package com.intellecta.intellecta_backend.config;

import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.module.SimpleModule;
import tools.jackson.databind.ser.std.StdSerializer;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Sends every stored time with its offset, for example "2026-03-10T09:00:00Z". Without the "Z" a
 * browser reads the time as its own local time and shows the wrong hour, and near midnight the wrong day.
 */
@Configuration
public class JsonTimeConfig {

    @Bean
    public JsonMapperBuilderCustomizer utcTimes() {
        return builder -> builder.addModule(new SimpleModule("utc-times").addSerializer(new UtcSerializer()));
    }

    private static class UtcSerializer extends StdSerializer<LocalDateTime> {

        UtcSerializer() {
            super(LocalDateTime.class);
        }

        @Override
        public void serialize(LocalDateTime utc, JsonGenerator json, SerializationContext context) {
            json.writeString(DateTimeFormatter.ISO_LOCAL_DATE_TIME.format(utc) + "Z");
        }
    }
}
