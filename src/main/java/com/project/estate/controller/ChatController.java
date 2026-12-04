package com.project.estate.controller;

import com.project.estate.common.response.ApiResponse;
import com.project.estate.dto.request.ChatRequest;
import com.project.estate.dto.response.ChatHistoryMessageResponse;
import com.project.estate.dto.response.ChatResponse;
import com.project.estate.service.ai.AiChatService;
import com.project.estate.service.ai.ConversationIdResolver;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

@Validated
@RestController
@RequestMapping("/v1/ai")
@RequiredArgsConstructor
@Tag(
    name = "AI Assistant",
    description =
        "Endpoints for ThompBui Estates AI Consultant with PostgreSQL persistent chat memory, Tool Calling, and Policy RAG")
public class ChatController {

  private final AiChatService aiChatService;
  private final ConversationIdResolver conversationIdResolver;

  @PostMapping("/chat")
  @Operation(
      summary = "Chat with AI Assistant (POST)",
      description =
          "Sends a message, invokes live database tools when needed, and retains conversation context in PostgreSQL.")
  public ApiResponse<ChatResponse> chatPost(
      @RequestBody @Valid ChatRequest request,
      HttpServletRequest httpRequest,
      HttpServletResponse httpResponse) {
    String resolvedId =
        conversationIdResolver.resolve(request.conversationId(), httpRequest, httpResponse);
    String authenticatedUserId = conversationIdResolver.getAuthenticatedUserId().orElse(null);
    return ApiResponse.success(
        aiChatService.chat(resolvedId, authenticatedUserId, request.message()));
  }

  @GetMapping("/chat")
  @Operation(
      summary = "Chat with AI Assistant (GET)",
      description =
          "Quick query-param endpoint to chat with live tool calling and persistent PostgreSQL memory.")
  public ApiResponse<ChatResponse> chatGet(
      @RequestParam(defaultValue = "ThompBui Estates có những loại hình bất động sản nào?")
          String message,
      @RequestParam(required = false)
          @Size(max = 36, message = "Conversation ID must be at most 36 characters")
          String conversationId,
      HttpServletRequest httpRequest,
      HttpServletResponse httpResponse) {
    String resolvedId = conversationIdResolver.resolve(conversationId, httpRequest, httpResponse);
    String authenticatedUserId = conversationIdResolver.getAuthenticatedUserId().orElse(null);
    return ApiResponse.success(aiChatService.chat(resolvedId, authenticatedUserId, message));
  }

  @PostMapping("/knowledge/ask")
  @Operation(
      summary = "Ask Policy & Legal RAG Assistant (POST)",
      description =
          "Answers questions about deposit rules, legal procedures, taxes, and buying workflows grounded in ThompBui Estates policy documents via Modular RAG + pgvector.")
  public ApiResponse<ChatResponse> askKnowledgePost(
      @RequestBody @Valid ChatRequest request,
      HttpServletRequest httpRequest,
      HttpServletResponse httpResponse) {
    String resolvedId =
        conversationIdResolver.resolve(request.conversationId(), httpRequest, httpResponse);
    String authenticatedUserId = conversationIdResolver.getAuthenticatedUserId().orElse(null);
    return ApiResponse.success(
        aiChatService.askKnowledge(resolvedId, authenticatedUserId, request.message()));
  }

  @GetMapping("/knowledge/ask")
  @Operation(
      summary = "Ask Policy & Legal RAG Assistant (GET)",
      description = "Quick query-param endpoint for policy and legal RAG Q&A.")
  public ApiResponse<ChatResponse> askKnowledgeGet(
      @RequestParam
          @NotBlank(message = "Question must not be blank")
          @Size(max = 500, message = "Question must be at most 500 characters")
          String message,
      @RequestParam(required = false)
          @Size(max = 36, message = "Conversation ID must be at most 36 characters")
          String conversationId,
      HttpServletRequest httpRequest,
      HttpServletResponse httpResponse) {
    String resolvedId = conversationIdResolver.resolve(conversationId, httpRequest, httpResponse);
    String authenticatedUserId = conversationIdResolver.getAuthenticatedUserId().orElse(null);
    return ApiResponse.success(
        aiChatService.askKnowledge(resolvedId, authenticatedUserId, message));
  }

  @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
  @Operation(
      summary = "Stream AI Assistant response (SSE)",
      description =
          "Streams tokens in real time with tool calling and saves conversation history to PostgreSQL.")
  public Flux<String> stream(
      @RequestParam(defaultValue = "Giới thiệu ngắn gọn về sàn bất động sản ThompBui Estates")
          String message,
      @RequestParam(required = false)
          @Size(max = 36, message = "Conversation ID must be at most 36 characters")
          String conversationId,
      HttpServletRequest httpRequest,
      HttpServletResponse httpResponse) {
    String resolvedId = conversationIdResolver.resolve(conversationId, httpRequest, httpResponse);
    String authenticatedUserId = conversationIdResolver.getAuthenticatedUserId().orElse(null);
    httpResponse.setHeader("X-Conversation-Id", resolvedId);
    return aiChatService.streamChat(resolvedId, authenticatedUserId, message);
  }

  @GetMapping("/conversations/current/messages")
  @Operation(
      summary = "Get active conversation history",
      description =
          "Retrieves message history for the current JWT user or guest cookie without requiring an explicit conversationId.")
  public ApiResponse<List<ChatHistoryMessageResponse>> getCurrentHistory(
      HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
    String resolvedId = conversationIdResolver.resolve(null, httpRequest, httpResponse);
    return ApiResponse.success(aiChatService.getConversationHistory(resolvedId));
  }

  @DeleteMapping("/conversations/current")
  @Operation(
      summary = "Clear active conversation history",
      description =
          "Clears message history for the current JWT user or guest cookie without requiring an explicit conversationId.")
  public ApiResponse<Void> clearCurrentHistory(
      HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
    String resolvedId = conversationIdResolver.resolve(null, httpRequest, httpResponse);
    aiChatService.clearConversationHistory(resolvedId);
    return ApiResponse.success();
  }

  @GetMapping("/conversations/{conversationId}/messages")
  @Operation(
      summary = "Get conversation history by ID",
      description =
          "Retrieves the active message window stored in PostgreSQL for the given conversationId.")
  public ApiResponse<List<ChatHistoryMessageResponse>> getHistory(
      @PathVariable
          @NotBlank
          @Size(max = 36, message = "Conversation ID must be at most 36 characters")
          String conversationId) {
    return ApiResponse.success(aiChatService.getConversationHistory(conversationId));
  }

  @DeleteMapping("/conversations/{conversationId}")
  @Operation(
      summary = "Clear conversation history by ID",
      description = "Deletes all stored messages in PostgreSQL for the given conversationId.")
  public ApiResponse<Void> clearHistory(
      @PathVariable
          @NotBlank
          @Size(max = 36, message = "Conversation ID must be at most 36 characters")
          String conversationId) {
    aiChatService.clearConversationHistory(conversationId);
    return ApiResponse.success();
  }
}
