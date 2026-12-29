package com.dawn.notification.controller;

import com.dawn.common.core.dto.response.ResponseObject;
import com.dawn.common.infra.redis.RedisKeyHelper;
import com.dawn.common.core.utils.SecurityUtils;
import com.dawn.notification.service.ShowtimeSseTokenStore;
import com.dawn.notification.service.SseService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.Map;

@RestController
@RequestMapping("/notification")
@RequiredArgsConstructor
public class NotificationController {

    private final SseService sseService;
    private final ShowtimeSseTokenStore tokenStore;

    @Value("${app.sse.require-token:false}")
    private boolean requireToken;

    @PostMapping("/subscribe/showtime/{showtimeId}/token")
    @PreAuthorize("isAuthenticated()")
    public ResponseObject<Map<String, Object>> issueShowtimeToken(@PathVariable Long showtimeId) {
        String token = tokenStore.issue(showtimeId, SecurityUtils.getCurrentUserId());
        return ResponseObject.success(Map.of(
                "token", token,
                "expiresInSeconds", tokenStore.getTtlSeconds()
        ));
    }

    @GetMapping(value = "/subscribe/showtime/{showtimeId}", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<SseEmitter> subscribe(
            @PathVariable Long showtimeId,
            @RequestParam String clientId,
            @RequestParam(required = false) String token) {
        if ((requireToken || (token != null && !token.isBlank())) && !tokenStore.validate(token, showtimeId)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        HttpHeaders headers = new HttpHeaders();
        headers.add(HttpHeaders.CACHE_CONTROL, "no-cache");
        headers.add(HttpHeaders.CONNECTION, "keep-alive");
        headers.add("X-Accel-Buffering", "no");

        SseEmitter emitter = sseService.subscribe(RedisKeyHelper
                .showtimeChannel(showtimeId), clientId);
        return ResponseEntity
                .ok()
                .headers(headers)
                .body(emitter);
    }

}
