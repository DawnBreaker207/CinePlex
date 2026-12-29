package com.dawn.notification.service;

import com.dawn.common.core.dto.event.BookingCompleteEvent;
import com.dawn.common.core.utils.BarcodeUtils;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.mail.javamail.MimeMessagePreparator;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class EmailService {
    private final JavaMailSender mailSender;

    private final TemplateEngine templateEngine;

    @Value("${app.mail.from:${spring.mail.username}}")
    private String fromAddress;

    public void sendReservationEmail(BookingCompleteEvent event) {
        String barcodeBase64 = BarcodeUtils.generateCode128(event.reservationCode(), 300, 100);

        MimeMessagePreparator messagePreparator = mimeMessage -> {
            MimeMessageHelper messageHelper = new MimeMessageHelper(mimeMessage, true);
            messageHelper.setFrom(fromAddress);
            messageHelper.setTo(event.to());
            messageHelper.setSubject("[Thông tin vé phim] - Đặt vé trực tuyến thành công / Your online ticket purchase has been successful");

            Context context = new Context();
            context.setVariable("name", event.name());
            context.setVariable("reservationId", event.reservationCode());
            context.setVariable("movieName", event.movieName());
            context.setVariable("theaterName", event.theaterName());
            context.setVariable("showtimeSession", event.showtimeSession());
            context.setVariable("seats", event.seats());
            context.setVariable("paymentTime", event.paymentTime());
            context.setVariable("total", event.total());
            context.setVariable("barcode", barcodeBase64);

            String html = templateEngine.process("email", context);
            messageHelper.setText(html, true);
        };

        mailSender.send(messagePreparator);
    }

    public void sendVerificationEmail(String to, String verifyLink) {
        MimeMessagePreparator messagePreparator = mimeMessage -> {
            MimeMessageHelper messageHelper = new MimeMessageHelper(mimeMessage, true);
            messageHelper.setFrom(fromAddress);
            messageHelper.setTo(to);
            messageHelper.setSubject("[CinePlex] Verify your email / Xác minh email của bạn");
            messageHelper.setText(
                    "<p>Please verify your email by clicking the link below (valid for 24 hours):</p>"
                            + "<p><a href=\"" + HtmlUtils.htmlEscape(verifyLink) + "\">Verify email</a></p>"
                            + "<p>If you did not register, ignore this email.</p>",
                    true);
        };

        mailSender.send(messagePreparator);
    }

    public void sendReportEmail(String to, byte[] pdfBytes, String filename) {
        MimeMessagePreparator messagePreparator = mimeMessage -> {
            MimeMessageHelper messageHelper = new MimeMessageHelper(mimeMessage, true);
            messageHelper.setFrom(fromAddress);
            messageHelper.setTo(to);
            messageHelper.setSubject("[CinePlex] Daily revenue report");
            messageHelper.setText("<p>Yesterday's revenue report is attached.</p>", true);
            messageHelper.addAttachment(filename, new ByteArrayResource(pdfBytes));
        };

        mailSender.send(messagePreparator);
    }

    public void sendPasswordResetEmail(String to, String resetLink) {
        MimeMessagePreparator messagePreparator = mimeMessage -> {
            MimeMessageHelper messageHelper = new MimeMessageHelper(mimeMessage, true);
            messageHelper.setFrom(fromAddress);
            messageHelper.setTo(to);
            messageHelper.setSubject("[CinePlex] Reset your password / Đặt lại mật khẩu");
            messageHelper.setText(
                    "<p>Reset your password by clicking the link below (valid for 30 minutes):</p>"
                            + "<p><a href=\"" + HtmlUtils.htmlEscape(resetLink) + "\">Reset password</a></p>"
                            + "<p>If you did not request this, ignore this email.</p>",
                    true);
        };

        mailSender.send(messagePreparator);
    }

    public void sendShowtimeCanceledEmail(String to, String movieTitle, String showtimeInfo,
            String reservationCode, boolean wasPaid) {
        MimeMessagePreparator messagePreparator = mimeMessage -> {
            MimeMessageHelper messageHelper = new MimeMessageHelper(mimeMessage, true);
            messageHelper.setFrom(fromAddress);
            messageHelper.setTo(to);
            messageHelper.setSubject("[CinePlex] Showtime canceled / Suất chiếu đã bị hủy");
            String refundNote = wasPaid
                    ? "<p>Your payment will be refunded. Our team will contact you about the refund.</p>"
                    : "<p>No payment was taken for this reservation.</p>";
            messageHelper.setText(
                    "<p>Showtime " + HtmlUtils.htmlEscape(showtimeInfo) + " of \""
                            + HtmlUtils.htmlEscape(movieTitle) + "\" has been canceled.</p>"
                            + "<p>Reservation: " + HtmlUtils.htmlEscape(reservationCode) + "</p>"
                            + refundNote,
                    true);
        };

        mailSender.send(messagePreparator);
    }

    public void sendWaitlistSeatAvailableEmail(String to, String movieTitle, String showtimeInfo, int seatsFreed) {
        MimeMessagePreparator messagePreparator = mimeMessage -> {
            MimeMessageHelper messageHelper = new MimeMessageHelper(mimeMessage, true);
            messageHelper.setFrom(fromAddress);
            messageHelper.setTo(to);
            messageHelper.setSubject("[CinePlex] Seats available / Có ghế trống cho suất chiếu bạn đang chờ");
            messageHelper.setText(
                    "<p>Good news! " + seatsFreed + " seat(s) just opened up for \""
                            + HtmlUtils.htmlEscape(movieTitle) + "\" (" + HtmlUtils.htmlEscape(showtimeInfo) + ").</p>"
                            + "<p>Book quickly on CinePlex before they are taken!</p>",
                    true);
        };

        mailSender.send(messagePreparator);
    }

}
