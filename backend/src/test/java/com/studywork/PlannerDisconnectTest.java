package com.studywork;

import com.studywork.exception.GlobalExceptionHandler;
import org.apache.catalina.connector.ClientAbortException;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;

class PlannerDisconnectTest {
    @RestController
    static class BrokenConnection {
        @PostMapping("/disconnected")
        public void disconnected() throws AsyncRequestNotUsableException {
            throw new AsyncRequestNotUsableException("Write failed", new ClientAbortException("closed"));
        }
    }

    @Test
    void doesNotWriteAnotherErrorBodyToAnUnusableStream() throws Exception {
        MockMvcBuilders.standaloneSetup(new BrokenConnection())
                .setControllerAdvice(new GlobalExceptionHandler()).build()
                .perform(post("/disconnected"))
                .andExpect(content().string(""));
    }
}
