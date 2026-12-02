package com.example.wallet.security;

import com.example.wallet.exception.GlobalExceptionHandler;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Requires a valid {@code X-API-Key} header on everything under /api/. Health checks, the OpenAPI
 * document and Swagger UI stay public. The key itself is never logged.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)   // after RequestIdFilter, so rejections carry a request id
public class ApiKeyAuthFilter extends OncePerRequestFilter {

    public static final String API_KEY_HEADER = "X-API-Key";
    public static final String CLIENT_ID_ATTRIBUTE = "wallet.clientId";
    private static final String PROTECTED_PREFIX = "/api/";

    private static final Logger log = LoggerFactory.getLogger(ApiKeyAuthFilter.class);

    private final ApiKeyAuthenticator authenticator;
    private final ObjectMapper json;

    public ApiKeyAuthFilter(ApiKeyAuthenticator authenticator, ObjectMapper json) {
        this.authenticator = authenticator;
        this.json = json;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith(PROTECTED_PREFIX);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Optional<String> clientId = authenticator.authenticate(request.getHeader(API_KEY_HEADER));
        if (clientId.isEmpty()) {
            log.warn("Rejected {} {}: missing or invalid API key", request.getMethod(), request.getRequestURI());
            reject(request, response);
            return;
        }
        request.setAttribute(CLIENT_ID_ATTRIBUTE, clientId.get());
        chain.doFilter(request, response);
    }

    private void reject(HttpServletRequest request, HttpServletResponse response) throws IOException {
        ProblemDetail problem = GlobalExceptionHandler.problem(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED",
                "A valid API key is required in the " + API_KEY_HEADER + " header");
        problem.setInstance(URI.create(request.getRequestURI()));
        response.setStatus(HttpStatus.UNAUTHORIZED.value());
        response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "ApiKey");
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        json.writeValue(response.getOutputStream(), problem);
    }
}
