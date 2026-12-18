package com.studywork.dto.response;

/**
 * Authentication response. Approved users receive a bearer token; users still
 * awaiting an administrator decision receive their safe profile with a null
 * token and {@code requiresApproval=true}.
 */
public class AuthResponse {

    private String token;
    private String tokenType;
    private long expiresIn;
    private UserResponse user;
    private boolean requiresApproval;

    public AuthResponse() {
    }

    public AuthResponse(String token, long expiresInSeconds, UserResponse user) {
        this.token = token;
        this.tokenType = token == null ? null : "Bearer";
        this.expiresIn = expiresInSeconds;
        this.user = user;
        this.requiresApproval = token == null;
    }

    public static AuthResponse awaitingApproval(UserResponse user) {
        return new AuthResponse(null, 0, user);
    }

    public String getToken() {
        return token;
    }

    public void setToken(String token) {
        this.token = token;
    }

    public String getTokenType() {
        return tokenType;
    }

    public void setTokenType(String tokenType) {
        this.tokenType = tokenType;
    }

    /** Seconds until the token expires (from app.jwt.expiration, millis → seconds). */
    public long getExpiresIn() {
        return expiresIn;
    }

    public void setExpiresIn(long expiresIn) {
        this.expiresIn = expiresIn;
    }

    public UserResponse getUser() {
        return user;
    }

    public void setUser(UserResponse user) {
        this.user = user;
    }

    public boolean isRequiresApproval() {
        return requiresApproval;
    }

    public void setRequiresApproval(boolean requiresApproval) {
        this.requiresApproval = requiresApproval;
    }
}
