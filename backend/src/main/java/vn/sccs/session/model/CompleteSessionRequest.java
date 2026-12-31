package vn.sccs.session.model;

import jakarta.validation.constraints.Size;

public record CompleteSessionRequest(
    @Size(max = 255) String note
) {}
