package com.intellecta.intellecta_backend;

import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import org.springframework.boot.SpringApplication;

import java.util.TimeZone;

import static org.assertj.core.api.Assertions.assertThat;

class IntellectaBackendApplicationTest {

    @Test
    void theServerRunsInUtcWhateverTheMachineIsSetTo() {
        TimeZone before = TimeZone.getDefault();
        try (MockedStatic<SpringApplication> spring = Mockito.mockStatic(SpringApplication.class)) {
            TimeZone.setDefault(TimeZone.getTimeZone("Asia/Karachi"));
            spring.when(() -> SpringApplication.run(IntellectaBackendApplication.class, new String[0])).thenAnswer(call -> {
                assertThat(TimeZone.getDefault().getID()).as("zone while Spring starts").isEqualTo("UTC");
                return null;
            });

            IntellectaBackendApplication.main(new String[0]);

            spring.verify(() -> SpringApplication.run(IntellectaBackendApplication.class, new String[0]));
        } finally {
            TimeZone.setDefault(before);
        }
    }
}
