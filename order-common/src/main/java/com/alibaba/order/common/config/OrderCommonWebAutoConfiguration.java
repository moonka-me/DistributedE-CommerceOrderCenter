package com.alibaba.order.common.config;

import com.alibaba.order.common.context.DataPermissionFilter;
import com.alibaba.order.common.context.DataScopeProvider;
import com.alibaba.order.common.exception.BusinessException;
import com.alibaba.order.common.result.ErrorCode;
import com.alibaba.order.common.result.Result;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.DispatcherServlet;
import org.springframework.web.servlet.HandlerExceptionResolver;

@Slf4j
@AutoConfiguration
@RestControllerAdvice
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnClass(DispatcherServlet.class)
public class OrderCommonWebAutoConfiguration {
    @Bean
    @ConditionalOnMissingBean
    TraceIdFilter traceIdFilter() {
        return new TraceIdFilter();
    }

    @Bean
    FilterRegistrationBean<TraceIdFilter> traceIdFilterRegistration(TraceIdFilter filter) {
        FilterRegistrationBean<TraceIdFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        registration.addUrlPatterns("/*");
        return registration;
    }

    @Bean
    @ConditionalOnMissingBean(DataScopeProvider.class)
    DataScopeProvider defaultDataScopeProvider(Environment environment) {
        if ("header".equalsIgnoreCase(environment.getProperty("order.data-scope.mode"))) {
            return DataScopeProvider.fromHeaders();
        }
        return DataScopeProvider.failClosed();
    }

    @Bean
    @ConditionalOnMissingBean
    DataPermissionFilter dataPermissionFilter(
        DataScopeProvider provider,
        @Qualifier("handlerExceptionResolver") HandlerExceptionResolver exceptionResolver) {
        return new DataPermissionFilter(provider, exceptionResolver);
    }

    @Bean
    FilterRegistrationBean<DataPermissionFilter> dataPermissionFilterRegistration(DataPermissionFilter filter) {
        FilterRegistrationBean<DataPermissionFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 1);
        registration.addUrlPatterns("/*");
        return registration;
    }

    @ExceptionHandler(BusinessException.class)
    ResponseEntity<Result<Void>> handleBusinessException(BusinessException exception) {
        int code = exception.getCode();
        HttpStatus status = HttpStatus.resolve(code);
        if (status == null) {
            log.error("Unsupported business error code: {}", code, exception);
            status = HttpStatus.INTERNAL_SERVER_ERROR;
            return response(ErrorCode.SYSTEM_ERROR, ErrorCode.SYSTEM_ERROR.getMessage(), status);
        }
        log.warn("Business exception: code={}, message={}", code, exception.getMessage());
        return ResponseEntity.status(status).body(Result.fail(code, exception.getMessage()));
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, BindException.class})
    ResponseEntity<Result<Void>> handleBindingException(BindException exception) {
        String message = exception.getBindingResult().getAllErrors().stream()
            .findFirst()
            .map(error -> error instanceof FieldError fieldError
                ? fieldError.getField() + ": " + fieldError.getDefaultMessage()
                : error.getDefaultMessage())
            .orElse(ErrorCode.BAD_REQUEST.getMessage());
        return response(ErrorCode.BAD_REQUEST, message, HttpStatus.BAD_REQUEST);
    }

    @ExceptionHandler({ConstraintViolationException.class, HttpMessageNotReadableException.class})
    ResponseEntity<Result<Void>> handleBadRequest(Exception exception) {
        String message = exception.getMessage();
        if (message == null || message.isBlank()) {
            message = ErrorCode.BAD_REQUEST.getMessage();
        }
        return response(ErrorCode.BAD_REQUEST, message, HttpStatus.BAD_REQUEST);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<Result<Void>> handleUnknownException(Exception exception) {
        log.error("Unhandled system exception", exception);
        return response(ErrorCode.SYSTEM_ERROR, ErrorCode.SYSTEM_ERROR.getMessage(), HttpStatus.INTERNAL_SERVER_ERROR);
    }

    private ResponseEntity<Result<Void>> response(ErrorCode errorCode, String message, HttpStatus status) {
        return ResponseEntity.status(status).body(Result.fail(errorCode, message));
    }
}
