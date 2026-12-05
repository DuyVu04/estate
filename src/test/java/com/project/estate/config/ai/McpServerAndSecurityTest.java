package com.project.estate.config.ai;

import static org.junit.jupiter.api.Assertions.*;

import com.project.estate.security.McpApiKeyFilter;
import com.project.estate.service.PropertyService;
import com.project.estate.tool.PropertyTools;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class McpServerAndSecurityTest {

  @Test
  @DisplayName(
      "McpServerConfig exposes exactly 3 read-only PropertyTools and excludes personal ReservationTools")
  void mcpServerConfig_ExposesOnlyReadOnlyPropertyTools() {
    PropertyTools propertyTools = new PropertyTools(new PropertyService(null, null, null));
    McpServerConfig config = new McpServerConfig();

    ToolCallbackProvider provider = config.propertyMcpToolCallbackProvider(propertyTools);
    ToolCallback[] callbacks = provider.getToolCallbacks();

    assertEquals(3, callbacks.length);
    Set<String> names =
        Arrays.stream(callbacks)
            .map(cb -> cb.getToolDefinition().name())
            .collect(Collectors.toSet());

    assertEquals(
        Set.of("searchProperties", "getPropertyDetail", "checkPropertyAvailability"), names);
    assertFalse(names.contains("getMyReservations"));
  }

  @Test
  @DisplayName(
      "McpApiKeyFilter enforces X-MCP-API-Key or Bearer key on /api/mcp while passing OPTIONS and non-MCP paths")
  void mcpApiKeyFilter_EnforcesApiKeyAndPassesNonMcpTraffic() throws Exception {
    AiProperties props =
        new AiProperties(null, null, null, null, new AiProperties.Mcp("secret-mcp-2026"));
    McpApiKeyFilter filter = new McpApiKeyFilter(props);

    // 1. Missing key on /api/mcp -> 401
    MockHttpServletRequest unauthReq = new MockHttpServletRequest("POST", "/api/mcp");
    unauthReq.setContextPath("/api");
    MockHttpServletResponse unauthRes = new MockHttpServletResponse();
    MockFilterChain unauthChain = new MockFilterChain();
    filter.doFilter(unauthReq, unauthRes, unauthChain);
    assertEquals(401, unauthRes.getStatus());
    assertNull(unauthChain.getRequest());

    // 2. Wrong key on /api/mcp -> 401
    MockHttpServletRequest wrongReq = new MockHttpServletRequest("POST", "/api/mcp");
    wrongReq.setContextPath("/api");
    wrongReq.addHeader(McpApiKeyFilter.MCP_API_KEY_HEADER, "wrong-key");
    MockHttpServletResponse wrongRes = new MockHttpServletResponse();
    MockFilterChain wrongChain = new MockFilterChain();
    filter.doFilter(wrongReq, wrongRes, wrongChain);
    assertEquals(401, wrongRes.getStatus());
    assertNull(wrongChain.getRequest());

    // 3. Valid X-MCP-API-Key -> passes through
    MockHttpServletRequest okHeaderReq = new MockHttpServletRequest("POST", "/api/mcp");
    okHeaderReq.setContextPath("/api");
    okHeaderReq.addHeader(McpApiKeyFilter.MCP_API_KEY_HEADER, "secret-mcp-2026");
    MockHttpServletResponse okHeaderRes = new MockHttpServletResponse();
    MockFilterChain okHeaderChain = new MockFilterChain();
    filter.doFilter(okHeaderReq, okHeaderRes, okHeaderChain);
    assertEquals(200, okHeaderRes.getStatus());
    assertNotNull(okHeaderChain.getRequest());

    // 4. Valid Authorization: Bearer <key> -> passes through
    MockHttpServletRequest okBearerReq = new MockHttpServletRequest("POST", "/api/mcp");
    okBearerReq.setContextPath("/api");
    okBearerReq.addHeader(HttpHeaders.AUTHORIZATION, "Bearer secret-mcp-2026");
    MockHttpServletResponse okBearerRes = new MockHttpServletResponse();
    MockFilterChain okBearerChain = new MockFilterChain();
    filter.doFilter(okBearerReq, okBearerRes, okBearerChain);
    assertEquals(200, okBearerRes.getStatus());
    assertNotNull(okBearerChain.getRequest());

    // 5. OPTIONS CORS preflight on /api/mcp -> passes without key
    MockHttpServletRequest optionsReq = new MockHttpServletRequest("OPTIONS", "/api/mcp");
    optionsReq.setContextPath("/api");
    MockHttpServletResponse optionsRes = new MockHttpServletResponse();
    MockFilterChain optionsChain = new MockFilterChain();
    filter.doFilter(optionsReq, optionsRes, optionsChain);
    assertNotNull(optionsChain.getRequest());

    // 6. Non-MCP endpoint (/api/v1/properties) -> untouched by McpApiKeyFilter
    MockHttpServletRequest restReq = new MockHttpServletRequest("GET", "/api/v1/properties");
    restReq.setContextPath("/api");
    MockHttpServletResponse restRes = new MockHttpServletResponse();
    MockFilterChain restChain = new MockFilterChain();
    filter.doFilter(restReq, restRes, restChain);
    assertNotNull(restChain.getRequest());
  }
}
