package com.dawn.notification.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.thymeleaf.TemplateEngine;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

@ExtendWith(MockitoExtension.class)
class EmailServiceTest {

    @Mock
    private JavaMailSender mailSender;

    @Mock
    private TemplateEngine templateEngine;

    @InjectMocks
    private EmailService emailService;

    @Test
    void verificationMailFailurePropagatesForQueueRetry() {
        doThrow(new MailSendException("SMTP unavailable"))
                .when(mailSender).send(any(org.springframework.mail.javamail.MimeMessagePreparator.class));

        assertThatThrownBy(() -> emailService.sendVerificationEmail("user@example.com", "https://example.com/verify"))
                .isInstanceOf(MailSendException.class)
                .hasMessage("SMTP unavailable");
    }
}
