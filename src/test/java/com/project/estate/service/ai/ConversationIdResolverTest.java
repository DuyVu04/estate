package com.project.estate.service.ai;

import static org.junit.jupiter.api.Assertions.*;

import com.project.estate.config.ai.AiProperties;
import com.project.estate.entity.User;
import com.project.estate.security.UserPrincipal;
import jakarta.servlet.http.Cookie;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

class ConversationIdResolverTest {

  private final AiProperties defaultProps = new AiProperties(null, null, null, null, null);
  private final ConversationIdResolver resolver = new ConversationIdResolver(defaultProps);

  @AfterEach
  void tearDown() {
    SecurityContextHolder.clearContext();
  }

  @Test
  @DisplayName("Priority 1: Explicit conversationId overrides JWT user and cookie")
  void resolve_ExplicitParamTakesHighestPriority() {
    authenticateUser("aaaa1111-2222-3333-4444-555555555555");
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.setCookies(new Cookie("ai_conversation_id", "cookie-id-123"));
    MockHttpServletResponse response = new MockHttpServletResponse();

    String resolved = resolver.resolve("  explicit-conv-001  ", request, response);

    assertEquals("explicit-conv-001", resolved);
    assertNull(response.getHeader(HttpHeaders.SET_COOKIE));
  }

  @Test
  @DisplayName(
      "Priority 1b: Explicit conversationId exceeding 36 characters throws IllegalArgumentException")
  void resolve_ExplicitParamTooLong_Throws() {
    String tooLong = "x".repeat(37);
    assertThrows(
        IllegalArgumentException.class,
        () ->
            resolver.resolve(tooLong, new MockHttpServletRequest(), new MockHttpServletResponse()));
  }

  @Test
  @DisplayName("Priority 2: Authenticated JWT userId is used when explicit param is omitted")
  void resolve_AuthenticatedUserTakesPriorityOverCookie() {
    String jwtUserId = "bbbb1111-2222-3333-4444-555555555555";
    authenticateUser(jwtUserId);
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.setCookies(new Cookie("ai_conversation_id", "cookie-id-123"));
    MockHttpServletResponse response = new MockHttpServletResponse();

    String resolved = resolver.resolve(null, request, response);

    assertEquals(jwtUserId, resolved);
    assertNull(response.getHeader(HttpHeaders.SET_COOKIE));
  }

  @Test
  @DisplayName("Priority 3: Guest cookie is reused without setting a new cookie")
  void resolve_GuestCookieReused() {
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.setCookies(new Cookie("ai_conversation_id", "cccc1111-2222-3333-4444-555555555555"));
    MockHttpServletResponse response = new MockHttpServletResponse();

    String resolved = resolver.resolve("   ", request, response);

    assertEquals("cccc1111-2222-3333-4444-555555555555", resolved);
    assertNull(response.getHeader(HttpHeaders.SET_COOKIE));
  }

  @Test
  @DisplayName(
      "Priority 4: Guest with no cookie generates 36-char UUID and writes HttpOnly Set-Cookie")
  void resolve_GuestWithoutCookieGeneratesUuidAndSetsCookie() {
    MockHttpServletRequest request = new MockHttpServletRequest();
    MockHttpServletResponse response = new MockHttpServletResponse();

    String resolved = resolver.resolve(null, request, response);

    assertNotNull(resolved);
    assertEquals(36, resolved.length());
    String setCookie = response.getHeader(HttpHeaders.SET_COOKIE);
    assertNotNull(setCookie);
    assertTrue(setCookie.contains("ai_conversation_id=" + resolved));
    assertTrue(setCookie.contains("HttpOnly"));
  }

  private void authenticateUser(String userId) {
    User user = User.builder().id(userId).email("vu@example.com").build();
    UserPrincipal principal = new UserPrincipal(user);
    UsernamePasswordAuthenticationToken auth =
        new UsernamePasswordAuthenticationToken(principal, null, List.of());
    SecurityContextHolder.getContext().setAuthentication(auth);
  }
}
