package com.project.estate.security;

import com.project.estate.config.ai.AiProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Protects the Model Context Protocol Streamable HTTP endpoint ({@code /mcp}) using a pre-shared
 * API key supplied via {@code X-MCP-API-Key} (or {@code Authorization: Bearer <key>} for MCP
 * clients that only expose a Bearer token field).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class McpApiKeyFilter extends OncePerRequestFilter {

  public static final String MCP_API_KEY_HEADER = "X-MCP-API-Key";
  private static final String BEARER_PREFIX = "Bearer ";
  private static final String MCP_ENDPOINT_PREFIX = "/mcp";

  private final AiProperties aiProperties;

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    if (HttpMethod.OPTIONS.matches(request.getMethod())) {
      return true;
    }
    return !isMcpPath(request);
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
      throws ServletException, IOException {

    String candidateKey = extractCandidateApiKey(request);
    String expectedKey = aiProperties.mcp().apiKey();

    if (candidateKey == null || !constantTimeEquals(expectedKey, candidateKey)) {
      log.warn(
          "[MCP_AUTH_REJECTED] Unauthorized MCP access attempt from ip={} path={}",
          request.getRemoteAddr(),
          request.getRequestURI());
      response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
      response.setCharacterEncoding(StandardCharsets.UTF_8.name());
      response.setContentType(MediaType.APPLICATION_JSON_VALUE);
      response.getWriter().write("{\"code\":1200,\"message\":\"Invalid or missing MCP API key\"}");
      return;
    }

    filterChain.doFilter(request, response);
  }

  public static boolean isMcpPath(HttpServletRequest request) {
    String path = resolveApplicationPath(request);
    return MCP_ENDPOINT_PREFIX.equals(path) || path.startsWith(MCP_ENDPOINT_PREFIX + "/");
  }

  private static String resolveApplicationPath(HttpServletRequest request) {
    String uri = request.getRequestURI();
    String contextPath = request.getContextPath();
    if (uri != null
        && contextPath != null
        && !contextPath.isEmpty()
        && uri.startsWith(contextPath)) {
      return uri.substring(contextPath.length());
    }
    if (uri != null && !uri.isEmpty()) {
      return uri;
    }
    String servletPath = request.getServletPath();
    return servletPath != null ? servletPath : "";
  }

  private static String extractCandidateApiKey(HttpServletRequest request) {
    String headerKey = request.getHeader(MCP_API_KEY_HEADER);
    if (headerKey != null && !headerKey.isBlank()) {
      return headerKey.trim();
    }
    String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
    if (authHeader != null && authHeader.startsWith(BEARER_PREFIX)) {
      String token = authHeader.substring(BEARER_PREFIX.length()).trim();
      if (!token.isEmpty()) {
        return token;
      }
    }
    return null;
  }

  private static boolean constantTimeEquals(String expected, String actual) {
    byte[] expectedBytes = expected.getBytes(StandardCharsets.UTF_8);
    byte[] actualBytes = actual.getBytes(StandardCharsets.UTF_8);
    return MessageDigest.isEqual(expectedBytes, actualBytes);
  }
}
