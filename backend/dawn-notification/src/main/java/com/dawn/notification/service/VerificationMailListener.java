package com.dawn.notification.service;

import com.dawn.common.core.constant.RabbitMQConstants;
import com.dawn.common.core.dto.event.EmailVerificationEvent;
import com.dawn.common.core.dto.event.PasswordResetEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
@Slf4j
@RequiredArgsConstructor
public class VerificationMailListener {

    private final EmailService emailService;

    @Value("${service.url.frontend}")
    private String frontendUrl;

    @RabbitListener(queues = RabbitMQConstants.QUEUE_NOTIFICATION_EMAIL_VERIFICATION,
            containerFactory = "notificationListenerContainerFactory")
    public void handleEmailVerification(EmailVerificationEvent event) {
        try {
            String link = frontendUrl + "/verify-email?token=" + event.token();
            emailService.sendVerificationEmail(event.to(), link);
            log.info("[Notification] Verification email sent");
        } catch (RuntimeException e) {
            log.error("[Notification] Failed to send verification email: {}", e.getClass().getSimpleName());
            throw e;
        }
    }

    @RabbitListener(queues = RabbitMQConstants.QUEUE_NOTIFICATION_PASSWORD_RESET,
            containerFactory = "notificationListenerContainerFactory")
    public void handlePasswordReset(PasswordResetEvent event) {
        try {
            String link = frontendUrl + "/reset-password?token=" + event.token();
            emailService.sendPasswordResetEmail(event.to(), link);
            log.info("[Notification] Password reset email sent");
        } catch (RuntimeException e) {
            log.error("[Notification] Failed to send password reset email: {}", e.getClass().getSimpleName());
            throw e;
        }
    }
}
