package com.project.estate.service.ai;

import com.project.estate.config.ai.AiProperties;
import com.project.estate.security.UserPrincipal;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Resolves the active AI conversation ID using a 4-step priority chain:
 *
 * <ol>
 *   <li>Explicit {@code conversationId} supplied by client
 *   <li>Authenticated user's UUID from Spring Security context (JWT)
 *   <li>Guest {@code ai_conversation_id} HTTP cookie
 *   <li>Newly generated UUID (automatically persisted via {@code Set-Cookie})
 * </ol>
 */
@Component
@RequiredArgsConstructor
public class ConversationIdResolver {

  private static final int MAX_CONVERSATION_ID_LENGTH = 36;

  private final AiProperties aiProperties;

  @Value("${jwt.cookie-secure:false}")
  private boolean cookieSecure;

  @Value("${jwt.cookie-same-site:Lax}")
  private String cookieSameSite;

  public String resolve(
      @Nullable String explicitConversationId,
      @Nullable HttpServletRequest request,
      @Nullable HttpServletResponse response) {

    // 1. Explicit conversationId from client request
    if (explicitConversationId != null && !explicitConversationId.isBlank()) {
      String trimmed = explicitConversationId.trim();
      if (trimmed.length() > MAX_CONVERSATION_ID_LENGTH) {
        throw new IllegalArgumentException(
            "Conversation ID must be at most " + MAX_CONVERSATION_ID_LENGTH + " characters");
      }
      return trimmed;
    }

    // 2. Authenticated user ID from JWT SecurityContext
    Optional<String> authenticatedUserId = getAuthenticatedUserId();
    if (authenticatedUserId.isPresent()) {
      return authenticatedUserId.get();
    }

    // 3. Existing guest conversation cookie
    Optional<String> cookieConversationId = extractCookieConversationId(request);
    if (cookieConversationId.isPresent()) {
      return cookieConversationId.get();
    }

    // 4. Generate new UUID and set HttpOnly cookie for subsequent guest requests
    String generatedId = UUID.randomUUID().toString();
    writeConversationCookie(response, generatedId);
    return generatedId;
  }

  public Optional<String> getAuthenticatedUserId() {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication != null
        && authentication.isAuthenticated()
        && authentication.getPrincipal() instanceof UserPrincipal principal
        && principal.getUser() != null
        && principal.getUser().getId() != null
        && !principal.getUser().getId().isBlank()) {
      String userId = principal.getUser().getId().trim();
      if (userId.length() <= MAX_CONVERSATION_ID_LENGTH) {
        return Optional.of(userId);
      }
    }
    return Optional.empty();
  }

  private Optional<String> extractCookieConversationId(@Nullable HttpServletRequest request) {
    if (request == null || request.getCookies() == null) {
      return Optional.empty();
    }
    String cookieName = aiProperties.conversationCookie().name();
    for (Cookie cookie : request.getCookies()) {
      if (cookieName.equals(cookie.getName())
          && cookie.getValue() != null
          && !cookie.getValue().isBlank()) {
        String value = cookie.getValue().trim();
        if (value.length() <= MAX_CONVERSATION_ID_LENGTH) {
          return Optional.of(value);
        }
      }
    }
    return Optional.empty();
  }

  private void writeConversationCookie(
      @Nullable HttpServletResponse response, String conversationId) {
    if (response == null) {
      return;
    }
    AiProperties.ConversationCookie cookieCfg = aiProperties.conversationCookie();
    ResponseCookie cookie =
        ResponseCookie.from(cookieCfg.name(), conversationId)
            .httpOnly(true)
            .secure(cookieSecure)
            .sameSite(cookieSameSite)
            .path("/")
            .maxAge(cookieCfg.maxAge())
            .build();
    response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
  }
}
