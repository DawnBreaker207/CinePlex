package com.dawn.ai.config;

import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.ChatMessageDeserializer;
import dev.langchain4j.data.message.ChatMessageSerializer;
import dev.langchain4j.store.memory.chat.ChatMemoryStore;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;

/**
 * Stateless Redis-backed LangChain4j ChatMemoryStore with bounded TTL.
 * Replaces both HttpSession coupling and unbounded in-heap ChatMemory maps.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class RedisChatMemoryStore implements ChatMemoryStore {

    private static final String KEY_PREFIX = "ai:chat:mem:";
    private static final Duration MEMORY_TTL = Duration.ofMinutes(30);

    private final StringRedisTemplate stringRedisTemplate;

    @Override
    public List<ChatMessage> getMessages(Object memoryId) {
        if (memoryId == null) {
            return List.of();
        }
        try {
            String json = stringRedisTemplate.opsForValue().get(key(memoryId));
            if (json == null || json.isBlank()) {
                return List.of();
            }
            return ChatMessageDeserializer.messagesFromJson(json);
        } catch (RuntimeException e) {
            log.warn("Failed to load chat memory {}: {}", memoryId, e.getClass().getSimpleName());
            return List.of();
        }
    }

    @Override
    public void updateMessages(Object memoryId, List<ChatMessage> messages) {
        if (memoryId == null) {
            return;
        }
        try {
            String json = ChatMessageSerializer.messagesToJson(messages);
            stringRedisTemplate.opsForValue().set(key(memoryId), json, MEMORY_TTL);
        } catch (RuntimeException e) {
            log.warn("Failed to persist chat memory {}: {}", memoryId, e.getClass().getSimpleName());
        }
    }

    @Override
    public void deleteMessages(Object memoryId) {
        if (memoryId == null) {
            return;
        }
        try {
            stringRedisTemplate.delete(key(memoryId));
        } catch (RuntimeException e) {
            log.warn("Failed to clear chat memory {}: {}", memoryId, e.getClass().getSimpleName());
        }
    }

    private static String key(Object memoryId) {
        return KEY_PREFIX + memoryId;
    }
}
