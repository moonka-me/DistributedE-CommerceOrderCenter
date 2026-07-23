package com.alibaba.order.common.result;

import com.alibaba.order.common.config.OrderCommonWebAutoConfiguration;
import com.alibaba.order.common.exception.DependencyException;
import com.alibaba.order.common.exception.IdempotencyConflictException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.blankOrNullString;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = OrderCommonWebAutoConfigurationTest.TestController.class)
@EnableAutoConfiguration
@Import({OrderCommonWebAutoConfiguration.class, OrderCommonWebAutoConfigurationTest.TestController.class})
@TestPropertySource(properties = "order.data-scope.mode=header")
class OrderCommonWebAutoConfigurationTest {
    private static final String TENANT = "X-Tenant-Id";
    private static final String USER = "X-User-Id";
    private static final String TRACE = "X-Trace-Id";

    private final MockMvc mockMvc;

    @Autowired
    OrderCommonWebAutoConfigurationTest(MockMvc mockMvc) {
        this.mockMvc = mockMvc;
    }

    @Test
    void shouldReturnUnauthorizedResultWhenUserScopeIsMissing() throws Exception {
        mockMvc.perform(get("/test/success").header(TENANT, "1"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value(401))
            .andExpect(jsonPath("$.message").value("unauthorized"))
            .andExpect(jsonPath("$.traceId", not(blankOrNullString())))
            .andExpect(jsonPath("$.timestamp", greaterThan(0L)))
            .andExpect(header().exists(TRACE));

        assertNull(MDC.get("traceId"));
    }

    @Test
    void shouldReturnBadRequestResultWhenScopeIsMalformed() throws Exception {
        mockMvc.perform(get("/test/success").header(TENANT, "x").header(USER, "2"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value(400))
            .andExpect(jsonPath("$.message").value("bad request"));
    }

    @Test
    void shouldMapValidationExceptionToBadRequest() throws Exception {
        mockMvc.perform(post("/test/validate")
                .header(TENANT, "1")
                .header(USER, "2")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value(400))
            .andExpect(jsonPath("$.message", not(blankOrNullString())));
    }

    @Test
    void shouldMapBusinessConflictToConflict() throws Exception {
        mockMvc.perform(get("/test/conflict").header(TENANT, "1").header(USER, "2"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value(409))
            .andExpect(jsonPath("$.message").value("duplicate request"));
    }

    @Test
    void shouldMapDependencyExceptionToServiceUnavailable() throws Exception {
        mockMvc.perform(get("/test/dependency").header(TENANT, "1").header(USER, "2"))
            .andExpect(status().isServiceUnavailable())
            .andExpect(jsonPath("$.code").value(503))
            .andExpect(jsonPath("$.message").value("inventory unavailable"));
    }

    @Test
    void shouldHideUnknownExceptionDetails() throws Exception {
        mockMvc.perform(get("/test/unknown").header(TENANT, "1").header(USER, "2"))
            .andExpect(status().isInternalServerError())
            .andExpect(jsonPath("$.code").value(500))
            .andExpect(jsonPath("$.message").value("system error"))
            .andExpect(jsonPath("$.message").value(not("database password leaked")));
    }

    @Test
    void shouldIncludeCompleteResultEnvelopeAndPreserveValidTraceId() throws Exception {
        mockMvc.perform(get("/test/success")
                .header(TENANT, "1")
                .header(USER, "2")
                .header(TRACE, "caller-trace-1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value(200))
            .andExpect(jsonPath("$.message").value("success"))
            .andExpect(jsonPath("$.data.value").value("ok"))
            .andExpect(jsonPath("$.traceId").value("caller-trace-1"))
            .andExpect(jsonPath("$.timestamp", greaterThan(0L)))
            .andExpect(header().string(TRACE, "caller-trace-1"));

        assertNull(MDC.get("traceId"));
    }

    @RestController
    static class TestController {
        @GetMapping("/test/success")
        Result<Map<String, String>> success() {
            return Result.success(Map.of("value", "ok"));
        }

        @PostMapping("/test/validate")
        Result<Void> validate(@Valid @RequestBody TestRequest request) {
            return Result.success();
        }

        @GetMapping("/test/conflict")
        Result<Void> conflict() {
            throw new IdempotencyConflictException("duplicate request");
        }

        @GetMapping("/test/dependency")
        Result<Void> dependency() {
            throw new DependencyException("inventory unavailable");
        }

        @GetMapping("/test/unknown")
        Result<Void> unknown() {
            throw new IllegalStateException("database password leaked");
        }
    }

    record TestRequest(@NotBlank String name) {
    }

    @SpringBootConfiguration
    static class TestApplication {
    }
}
