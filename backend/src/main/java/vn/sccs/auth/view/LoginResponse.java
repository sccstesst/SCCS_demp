package vn.sccs.auth.view;

public record LoginResponse(String accessToken, String tokenType, long expiresIn, String role) {}
