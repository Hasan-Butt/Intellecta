package com.intellecta.intellecta_backend.support;

import com.intellecta.intellecta_backend.config.GlobalExceptionHandler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * Base for controller unit tests: real request mapping, validation and
 * {@link GlobalExceptionHandler}, but mocked services and no Spring context.
 * URL-level access rules are covered separately by SecurityConfigTest.
 */
@ExtendWith(MockitoExtension.class)
public abstract class ControllerTestSupport {

    protected MockMvc mvcFor(Object controller) {
        return MockMvcBuilders.standaloneSetup(controller)
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();
    }

    @AfterEach
    void clearAuthentication() {
        AuthTestSupport.logout();
    }
}
