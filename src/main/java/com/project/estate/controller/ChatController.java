package com.project.estate.controller;

import com.project.estate.common.response.ApiResponse;
import com.project.estate.dto.request.ChatRequest;
import com.project.estate.dto.response.ChatHistoryMessageResponse;
import com.project.estate.dto.response.ChatResponse;
import com.project.estate.service.AiChatService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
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
        "Endpoints for ThompBui Estates AI Consultant with PostgreSQL persistent chat memory")
public class ChatController {

  private final AiChatService aiChatService;

  @PostMapping("/chat")
  @Operation(
      summary = "Chat with AI Assistant (POST)",
      description =
          "Sends a message and retains conversation context in PostgreSQL. Generates a new UUID conversationId if omitted.")
  public ApiResponse<ChatResponse> chatPost(@RequestBody @Valid ChatRequest request) {
    return ApiResponse.success(aiChatService.chat(request.conversationId(), request.message()));
  }

  @GetMapping("/chat")
  @Operation(
      summary = "Chat with AI Assistant (GET)",
      description =
          "Quick query-param endpoint to chat and retain context in PostgreSQL using conversationId.")
  public ApiResponse<ChatResponse> chatGet(
      @RequestParam(defaultValue = "ThompBui Estates có những loại hình bất động sản nào?")
          String message,
      @RequestParam(required = false)
          @Size(max = 36, message = "Conversation ID must be at most 36 characters")
          String conversationId) {
    return ApiResponse.success(aiChatService.chat(conversationId, message));
  }

  @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
  @Operation(
      summary = "Stream AI Assistant response (SSE)",
      description =
          "Streams tokens in real time while saving conversation history to PostgreSQL. Returns resolved conversationId in X-Conversation-Id header.")
  public Flux<String> stream(
      @RequestParam(defaultValue = "Giới thiệu ngắn gọn về sàn bất động sản ThompBui Estates")
          String message,
      @RequestParam(required = false)
          @Size(max = 36, message = "Conversation ID must be at most 36 characters")
          String conversationId,
      HttpServletResponse response) {
    String resolvedId = aiChatService.resolveConversationId(conversationId);
    response.setHeader("X-Conversation-Id", resolvedId);
    return aiChatService.streamChat(resolvedId, message);
  }

  @GetMapping("/conversations/{conversationId}/messages")
  @Operation(
      summary = "Get conversation history",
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
      summary = "Clear conversation history",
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
