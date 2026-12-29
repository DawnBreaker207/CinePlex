package com.dawn.ai.controller;

import com.dawn.ai.service.AiAgentService;
import com.dawn.common.core.constant.security.AuthorizationExpressions;
import com.dawn.common.core.dto.response.ResponseObject;
import com.dawn.common.core.utils.SecurityUtils;
import dev.langchain4j.store.memory.chat.ChatMemoryStore;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.ratelimiter.annotation.RateLimiter;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.Clock;
import java.time.LocalDate;

@RestController
@RequestMapping("/ai")
@PreAuthorize(AuthorizationExpressions.CAN_VIEW_REPORTS)
@RequiredArgsConstructor
@Slf4j
public class AIAgentController {

    private final AiAgentService agent;
    private final ChatMemoryStore chatMemoryStore;
    private final Clock clock;

    @PostMapping("/chat")
    @RateLimiter(name = "limit")
    @CircuitBreaker(name = "external", fallbackMethod = "chatFallback")
    public ResponseObject<String> chat(@Valid @RequestBody ChatRequest question) {
        String memoryId = resolveMemoryId(question.getConversationId());
        String currentDate = LocalDate.now(clock).toString();
        String answer = agent.chat(memoryId, currentDate, question.getMessage());
        return ResponseObject.success(answer);
    }

    @DeleteMapping("/chat")
    public ResponseObject<Void> clearHistory(@RequestParam(required = false) String conversationId) {
        chatMemoryStore.deleteMessages(resolveMemoryId(conversationId));
        return ResponseObject.deleted();
    }

    private ResponseObject<String> chatFallback(ChatRequest question, Throwable cause) {
        log.warn("AI chat unavailable (fallback triggered): {}", cause.getClass().getSimpleName());
        return ResponseObject.success("Trá»£ lÃ½ AI Ä‘ang táº¡m báº­n hoáº·c quÃ¡ táº£i. Vui lÃ²ng thá»­ láº¡i sau Ã­t phÃºt.");
    }

    private String resolveMemoryId(String conversationId) {
        Long userId = SecurityUtils.getCurrentUserId();
        String conv = (conversationId == null || conversationId.isBlank()) ? "default" : conversationId.trim();
        return "user:" + (userId != null ? userId : "anon") + ":" + conv;
    }
}
