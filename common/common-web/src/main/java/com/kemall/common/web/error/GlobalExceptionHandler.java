package com.kemall.common.web.error;

import com.kemall.common.contract.error.BusinessException;
import com.kemall.common.contract.error.ErrorCodes;
import com.kemall.common.contract.result.Result;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 全局异常处理器：所有服务统一返回 Result。
 */
@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    public record FieldErrorDetail(String field, String message) {
    }

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<Result<Void>> handleBusiness(BusinessException e, HttpServletRequest request) {
        if (e.isExpected()) {
            log.warn("[BIZ] {} {} code={} msg={} context={}",
                    request.getMethod(), request.getRequestURI(), e.getCode(), e.getMessage(), safeContext(e));
        } else {
            log.error("[BIZ] {} {} code={}", request.getMethod(), request.getRequestURI(), e.getCode(), e);
        }
        return ResponseEntity.status(e.httpStatus())
                .body(Result.fail(e.getCode(), e.getMessage()));
    }

    @ExceptionHandler(BindException.class)
    public ResponseEntity<Result<List<FieldErrorDetail>>> handleBind(BindException e) {
        List<FieldErrorDetail> details = e.getBindingResult().getFieldErrors().stream()
                .map(this::toDetail)
                .collect(Collectors.toList());
        String msg = details.isEmpty() ? ErrorCodes.PARAM_INVALID.getMessage() : details.get(0).message();
        return ResponseEntity.badRequest()
                .body(Result.fail(ErrorCodes.PARAM_INVALID.getCode(), msg, details));
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<Result<List<FieldErrorDetail>>> handleConstraint(ConstraintViolationException e) {
        List<FieldErrorDetail> details = e.getConstraintViolations().stream()
                .map(this::toDetail)
                .collect(Collectors.toList());
        String msg = details.isEmpty() ? ErrorCodes.PARAM_INVALID.getMessage() : details.get(0).message();
        return ResponseEntity.badRequest()
                .body(Result.fail(ErrorCodes.PARAM_INVALID.getCode(), msg, details));
    }

    @ExceptionHandler({
            MissingServletRequestParameterException.class,
            MethodArgumentTypeMismatchException.class,
            HttpMessageNotReadableException.class,
            IllegalArgumentException.class
    })
    public ResponseEntity<Result<Void>> handleBadRequest(Exception e) {
        log.warn("[REQ] 参数错误: {}", e.getMessage());
        return ResponseEntity.badRequest()
                .body(Result.fail(ErrorCodes.PARAM_INVALID.getCode(), ErrorCodes.PARAM_INVALID.getMessage()));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Result<Void>> handleAccessDenied(AccessDeniedException e) {
        log.warn("[SEC] 权限不足: {}", e.getMessage());
        return ResponseEntity.status(403).body(Result.fail(ErrorCodes.FORBIDDEN));
    }

    @ExceptionHandler(DuplicateKeyException.class)
    public ResponseEntity<Result<Void>> handleDuplicateKey(DuplicateKeyException e) {
        log.warn("[DB] 唯一约束冲突: {}", e.getMessage());
        return ResponseEntity.status(409).body(Result.fail(ErrorCodes.CONFLICT));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Result<Void>> handleUnknown(Exception e, HttpServletRequest request) {
        log.error("[SYS] {} {}", request.getMethod(), request.getRequestURI(), e);
        return ResponseEntity.status(500).body(Result.fail(ErrorCodes.SYSTEM_ERROR));
    }

    private FieldErrorDetail toDetail(FieldError error) {
        return new FieldErrorDetail(error.getField(), error.getDefaultMessage());
    }

    private FieldErrorDetail toDetail(ConstraintViolation<?> violation) {
        return new FieldErrorDetail(violation.getPropertyPath().toString(), violation.getMessage());
    }

    private Map<String, Object> safeContext(BusinessException e) {
        Map<String, Object> context = e.getContext();
        if (context == null || context.isEmpty()) {
            return Map.of();
        }
        return context.entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey,
                        entry -> isSensitive(entry.getKey()) ? "***" : String.valueOf(entry.getValue())));
    }

    private boolean isSensitive(String key) {
        String lower = key.toLowerCase();
        return lower.contains("password") || lower.contains("secret") || lower.contains("token");
    }
}
