package com.studywork.dto.response;

/**
 * POST /api/v1/auth/register and /login response body:
 * token, tokenType, expiresIn (SECONDS), and user info.
 */
public class AuthResponse {

    private String token;
    private String tokenType;
    private long expiresIn;
    private UserResponse user;

    public AuthResponse() {
    }

    public AuthResponse(String token, long expiresInSeconds, UserResponse user) {
        this.token = token;
        this.tokenType = "Bearer";
        this.expiresIn = expiresInSeconds;
        this.user = user;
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
}
