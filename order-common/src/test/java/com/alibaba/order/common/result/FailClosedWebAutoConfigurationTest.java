package com.alibaba.order.common.result;

import com.alibaba.order.common.config.OrderCommonWebAutoConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.ResponseEntity;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

import static org.hamcrest.Matchers.blankOrNullString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = FailClosedWebAutoConfigurationTest.TestController.class)
@EnableAutoConfiguration
@Import({OrderCommonWebAutoConfiguration.class, FailClosedWebAutoConfigurationTest.TestController.class})
class FailClosedWebAutoConfigurationTest {
    private final MockMvc mockMvc;

    @Autowired
    FailClosedWebAutoConfigurationTest(MockMvc mockMvc) {
        this.mockMvc = mockMvc;
    }

    @Test
    void shouldRejectRequestsWhenNoTrustedScopeProviderIsConfigured() throws Exception {
        mockMvc.perform(get("/test/unconfigured"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value(401))
            .andExpect(jsonPath("$.traceId", not(blankOrNullString())));
    }

    @RestController
    static class TestController {
        @GetMapping("/test/unconfigured")
        ResponseEntity<Map<String, String>> endpoint() {
            return ResponseEntity.ok(Map.of("value", "must-not-run"));
        }
    }
}
