package com.carped.inventory.project.model;

import java.util.Set;

/** Estados de obras y trabajos (mismo ciclo de vida). */
public enum WorkStatus {
    PLANNED, IN_PROGRESS, SUSPENDED, FINISHED, CANCELLED;

    public Set<WorkStatus> next() {
        return switch (this) {
            case PLANNED -> Set.of(IN_PROGRESS, CANCELLED);
            case IN_PROGRESS -> Set.of(SUSPENDED, FINISHED, CANCELLED);
            case SUSPENDED -> Set.of(IN_PROGRESS, CANCELLED);
            case FINISHED, CANCELLED -> Set.of();
        };
    }
    public boolean terminal() { return this == FINISHED || this == CANCELLED; }
}
