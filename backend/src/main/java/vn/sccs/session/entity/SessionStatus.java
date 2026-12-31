package vn.sccs.session.entity;

public enum SessionStatus {
    OPEN_REQUESTED,
    DOOR_OPEN,
    DOOR_CLOSED,
    RECONCILING,
    COMPLETED,
    INTERRUPTED,
    EXCEPTION_PENDING,
    CANCELLED;

    public boolean isTerminal() {
        return this == COMPLETED || this == CANCELLED;
    }
}
