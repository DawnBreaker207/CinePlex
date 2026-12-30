package com.dawn.payment.service;

import com.dawn.common.core.constant.RabbitMQConstants;
import com.dawn.common.core.dto.event.RefundRequestedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class RefundRequestListener {

    private final PaymentService paymentService;

    @RabbitListener(queues = RabbitMQConstants.QUEUE_PAYMENT_REFUND_REQUESTED,
            containerFactory = "paymentListenerContainerFactory")
    public void handleRefundRequested(RefundRequestedEvent event) {
        paymentService.markRefundPending(event.reservationCode());
    }
}
