package com.intellecta.intellecta_backend.controller;

import com.intellecta.intellecta_backend.support.ControllerTestSupport;
import org.junit.jupiter.api.Test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class HelloControllerTest extends ControllerTestSupport {

    @Test
    void rootReturnsTheGreeting() throws Exception {
        mvcFor(new HelloController()).perform(get("/"))
            .andExpect(status().isOk())
            .andExpect(content().string("Greetings from Intellecta Backend!"));
    }
}
