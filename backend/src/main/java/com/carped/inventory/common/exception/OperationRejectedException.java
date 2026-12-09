package com.carped.inventory.common.exception;

import java.util.List;

/** Una operación sobre varias herramientas falló: no se guardó nada, y se informa el motivo de cada una. */
public class OperationRejectedException extends RuntimeException {
    public record Failure(Long assetId, String assetCode, String code, String message) {}

    private final List<Failure> failures;

    public OperationRejectedException(List<Failure> failures) {
        super(failures.size() == 1 ? failures.get(0).message() : failures.size() + " herramientas no pueden procesarse");
        this.failures = failures;
    }
    public List<Failure> getFailures() { return failures; }
    public boolean hasCode(String code) { return failures.stream().anyMatch(f -> f.code().equals(code)); }
}
