package vn.sccs.session.model;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import vn.sccs.session.entity.IoTEventType;

public record IoTEventRequest(
    @NotNull IoTEventType eventType,
    Boolean doorClosed,
    @Size(max = 255) String reason
) {}
