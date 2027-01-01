package com.intellecta.intellecta_backend.controller;

import com.intellecta.intellecta_backend.support.ControllerTestSupport;
import org.junit.jupiter.api.Test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TestControllerTest extends ControllerTestSupport {

    @Test
    void helloConfirmsTheConnection() throws Exception {
        mvcFor(new TestController()).perform(get("/api/hello"))
            .andExpect(status().isOk())
            .andExpect(content().string("Connection Successful! Hello from Spring Boot."));
    }
}
