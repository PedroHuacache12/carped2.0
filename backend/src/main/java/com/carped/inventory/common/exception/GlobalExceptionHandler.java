package com.carped.inventory.common.exception;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import java.util.stream.Collectors;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static ProblemDetail problem(HttpStatus status, String code, String detail) {
        ProblemDetail p = ProblemDetail.forStatusAndDetail(status, detail);
        p.setProperty("code", code);
        return p;
    }

    @ExceptionHandler(NotFoundException.class)
    ProblemDetail notFound(NotFoundException e) { return problem(HttpStatus.NOT_FOUND, "NOT_FOUND", e.getMessage()); }

    @ExceptionHandler(BusinessException.class)
    ProblemDetail business(BusinessException e) { return problem(HttpStatus.UNPROCESSABLE_ENTITY, e.getCode(), e.getMessage()); }

    @ExceptionHandler(InvalidCredentialsException.class)
    ProblemDetail credentials(InvalidCredentialsException e) { return problem(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", e.getMessage()); }

    @ExceptionHandler(AccessDeniedException.class)
    ProblemDetail denied(AccessDeniedException e) { return problem(HttpStatus.FORBIDDEN, "FORBIDDEN", "No tiene permiso para esta operación"); }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    ProblemDetail concurrency(OptimisticLockingFailureException e) {
        return problem(HttpStatus.CONFLICT, "CONCURRENT_MODIFICATION", "El registro fue modificado por otra persona. Actualice e intente de nuevo.");
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail integrity(DataIntegrityViolationException e) {
        return problem(HttpStatus.CONFLICT, "DATA_INTEGRITY", "La operación viola una restricción de datos (¿duplicado o ya asignado?).");
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail validation(MethodArgumentNotValidException e) {
        String detail = e.getBindingResult().getFieldErrors().stream()
                .map(f -> f.getField() + ": " + f.getDefaultMessage()).collect(Collectors.joining("; "));
        return problem(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", detail.isEmpty() ? "Datos inválidos" : detail);
    }
}
