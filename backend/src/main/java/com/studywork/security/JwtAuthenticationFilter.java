package com.studywork.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.security.web.util.matcher.AntPathRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * Extracts {@code Authorization: Bearer <token>}, validates it and populates
 * the {@link org.springframework.security.core.context.SecurityContext}.
 *
 * <p>Public credential, OTP, and password-reset endpoints are skipped so that
 * no token is processed there. Invalid/expired tokens simply leave the context
 * empty — the {@link AuthEntryPoint} then answers 401 when a protected
 * resource is requested.</p>
 */
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String AUTHORIZATION_HEADER = "Authorization";
    private static final String BEARER_PREFIX = "Bearer ";

    /** Public endpoints where the filter must not even look at the token. */
    private static final List<RequestMatcher> PUBLIC_MATCHERS = List.of(
            new AntPathRequestMatcher("/api/v1/auth/register"),
            new AntPathRequestMatcher("/api/v1/auth/login"),
            new AntPathRequestMatcher("/api/v1/auth/admin/login"),
            new AntPathRequestMatcher("/api/v1/auth/verify-otp"),
            new AntPathRequestMatcher("/api/v1/auth/resend-otp"),
            new AntPathRequestMatcher("/api/v1/auth/forgot-password"),
            new AntPathRequestMatcher("/api/v1/auth/reset-password"));

    private final JwtService jwtService;
    private final CustomUserDetailsService userDetailsService;

    public JwtAuthenticationFilter(JwtService jwtService, CustomUserDetailsService userDetailsService) {
        this.jwtService = jwtService;
        this.userDetailsService = userDetailsService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {

        // Skip all seven public credential/OTP/password-reset endpoints entirely.
        if (PUBLIC_MATCHERS.stream().anyMatch(m -> m.matches(request))) {
            filterChain.doFilter(request, response);
            return;
        }

        String header = request.getHeader(AUTHORIZATION_HEADER);
        if (header == null || !header.startsWith(BEARER_PREFIX)) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = header.substring(BEARER_PREFIX.length()).trim();
        try {
            if (jwtService.validateToken(token)) {
                String email = jwtService.extractEmail(token);
                UserDetails userDetails = userDetailsService.loadApprovedUserByUsername(email);

                if (userDetails != null) {
                    UsernamePasswordAuthenticationToken authentication =
                            new UsernamePasswordAuthenticationToken(
                                    userDetails, null, userDetails.getAuthorities());
                    authentication.setDetails(
                            new WebAuthenticationDetailsSource().buildDetails(request));

                    SecurityContextHolder.getContext().setAuthentication(authentication);
                }
            }
        } catch (RuntimeException ex) {
            // Invalid token / unknown user → leave the context empty; the
            // AuthenticationEntryPoint returns 401 for protected resources.
            SecurityContextHolder.clearContext();
        }

        filterChain.doFilter(request, response);
    }
}
