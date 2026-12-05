package com.project.estate.config.ai;

import com.project.estate.tool.PropertyTools;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Exposes strictly read-only {@link PropertyTools} over the Model Context Protocol (MCP) Streamable
 * HTTP endpoint ({@code /api/mcp}). Personal {@code ReservationTools} are intentionally excluded
 * from MCP exposure to protect user data privacy.
 */
@Configuration
public class McpServerConfig {

  @Bean
  public ToolCallbackProvider propertyMcpToolCallbackProvider(PropertyTools propertyTools) {
    return MethodToolCallbackProvider.builder().toolObjects(propertyTools).build();
  }
}
