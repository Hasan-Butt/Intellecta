package com.intellecta.intellecta_backend.util;

import com.intellecta.intellecta_backend.dto.ResourceLinkDto;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

class ResourceLinkConverterTest {

    private final ResourceLinkConverter converter = new ResourceLinkConverter();

    @Test
    void linksSurviveARoundTrip() {
        List<ResourceLinkDto> links = List.of(
            new ResourceLinkDto("Slides \"week 1\"", "https://example.com/a?b=1&c=2"),
            new ResourceLinkDto("Notes", null));

        List<ResourceLinkDto> restored = converter.convertToEntityAttribute(converter.convertToDatabaseColumn(links));

        assertThat(restored).extracting(ResourceLinkDto::getLabel, ResourceLinkDto::getUrl)
            .containsExactly(tuple("Slides \"week 1\"", "https://example.com/a?b=1&c=2"), tuple("Notes", null));
    }

    @Test
    void noLinksAreStoredAsNull() {
        assertThat(converter.convertToDatabaseColumn(null)).isNull();
        assertThat(converter.convertToDatabaseColumn(List.of())).isNull();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " ", "not json"})
    void missingOrUnreadableDataBecomesAnEmptyEditableList(String stored) {
        List<ResourceLinkDto> links = converter.convertToEntityAttribute(stored);

        assertThat(links).isEmpty();
        links.add(new ResourceLinkDto("Notes", "https://example.com"));
        assertThat(links).hasSize(1);
    }
}
