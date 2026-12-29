package com.dawn.booking.config;

import com.dawn.common.core.constant.RabbitMQConstants;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.config.RetryInterceptorBuilder;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.rabbit.retry.MessageRecoverer;
import org.springframework.amqp.rabbit.retry.RepublishMessageRecoverer;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.retry.backoff.ExponentialBackOffPolicy;
import org.springframework.retry.policy.SimpleRetryPolicy;
import org.springframework.retry.support.RetryTemplate;

@Configuration
public class BookingRabbitConfig {
    // payment.completed
    @Bean
    public Queue bookingPaymentCompletedQueue() {
        return QueueBuilder.durable(RabbitMQConstants.QUEUE_BOOKING_PAYMENT_COMPLETED)
                .withArgument("x-dead-letter-exchange", RabbitMQConstants.EXCHANGE_PAYMENT_DLX)
                .withArgument("x-dead-letter-routing-key", RabbitMQConstants.QUEUE_BOOKING_PAYMENT_COMPLETED_DLQ)
                .build();
    }

    @Bean
    public Queue bookingPaymentCompletedDlq() {
        return QueueBuilder.durable(RabbitMQConstants.QUEUE_BOOKING_PAYMENT_COMPLETED_DLQ).build();
    }

    @Bean
    public Binding bookingPaymentCompletedBinding(
            Queue bookingPaymentCompletedQueue,
            TopicExchange paymentExchange
    ) {
        return BindingBuilder
                .bind(bookingPaymentCompletedQueue)
                .to(paymentExchange)
                .with(RabbitMQConstants.RK_PAYMENT_COMPLETED);
    }

    @Bean
    public Binding bookingPaymentCompletedDlxBinding(
            Queue bookingPaymentCompletedDlq,
            DirectExchange paymentDlx
    ) {
        return BindingBuilder
                .bind(bookingPaymentCompletedDlq)
                .to(paymentDlx)
                .with(RabbitMQConstants.QUEUE_BOOKING_PAYMENT_COMPLETED_DLQ);
    }

    // payment.failed
    @Bean
    public Queue bookingPaymentFailedQueue() {
        return QueueBuilder.durable(RabbitMQConstants.QUEUE_BOOKING_PAYMENT_FAILED)
                .withArgument("x-dead-letter-exchange", RabbitMQConstants.EXCHANGE_PAYMENT_DLX)
                .withArgument("x-dead-letter-routing-key", RabbitMQConstants.QUEUE_BOOKING_PAYMENT_FAILED_DLQ)
                .build();
    }

    @Bean
    public Queue bookingPaymentFailedDlq() {
        return QueueBuilder.durable(RabbitMQConstants.QUEUE_BOOKING_PAYMENT_FAILED_DLQ).build();
    }

    @Bean
    public Binding bookingPaymentFailedBinding(
            Queue bookingPaymentFailedQueue,
            TopicExchange paymentExchange
    ) {
        return BindingBuilder
                .bind(bookingPaymentFailedQueue)
                .to(paymentExchange)
                .with(RabbitMQConstants.RK_PAYMENT_FAILED);
    }

    @Bean
    public Binding bookingPaymentFailedDlxBinding(
            Queue bookingPaymentFailedDlq,
            DirectExchange paymentDlx
    ) {
        return BindingBuilder
                .bind(bookingPaymentFailedDlq)
                .to(paymentDlx)
                .with(RabbitMQConstants.QUEUE_BOOKING_PAYMENT_FAILED_DLQ);
    }

    // Original-rk DLQ bindings: RepublishMessageRecoverer re-sends exhausted
    // transient retries with the original routing key (see RabbitMQConfig).
    @Bean
    public Binding bookingPaymentCompletedRecovererBinding(
            Queue bookingPaymentCompletedDlq,
            DirectExchange paymentDlx
    ) {
        return BindingBuilder
                .bind(bookingPaymentCompletedDlq)
                .to(paymentDlx)
                .with(RabbitMQConstants.RK_PAYMENT_COMPLETED);
    }

    @Bean
    public Binding bookingPaymentFailedRecovererBinding(
            Queue bookingPaymentFailedDlq,
            DirectExchange paymentDlx
    ) {
        return BindingBuilder
                .bind(bookingPaymentFailedDlq)
                .to(paymentDlx)
                .with(RabbitMQConstants.RK_PAYMENT_FAILED);
    }

    // cinema.showtime.canceled
    @Bean
    public TopicExchange cinemaExchange() {
        return new TopicExchange(RabbitMQConstants.EXCHANGE_CINEMA);
    }

    @Bean
    public Queue bookingShowtimeCanceledQueue() {
        return QueueBuilder.durable(RabbitMQConstants.QUEUE_CINEMA_SHOWTIME_CANCELED)
                .withArgument("x-dead-letter-exchange", RabbitMQConstants.EXCHANGE_CINEMA_DLX)
                .withArgument("x-dead-letter-routing-key", RabbitMQConstants.QUEUE_CINEMA_SHOWTIME_CANCELED_DLQ)
                .build();
    }

    @Bean
    public DirectExchange cinemaDlx() {
        return new DirectExchange(RabbitMQConstants.EXCHANGE_CINEMA_DLX, true, false);
    }

    @Bean
    public Queue bookingShowtimeCanceledDlq() {
        return QueueBuilder.durable(RabbitMQConstants.QUEUE_CINEMA_SHOWTIME_CANCELED_DLQ).build();
    }

    @Bean
    public Declarables bookingShowtimeCanceledDlqBindings(
            @Qualifier("bookingShowtimeCanceledDlq")
            Queue bookingShowtimeCanceledDlq,
            @Qualifier("cinemaDlx")
            DirectExchange cinemaDlx) {
        return new Declarables(
                BindingBuilder.bind(bookingShowtimeCanceledDlq).to(cinemaDlx)
                        .with(RabbitMQConstants.QUEUE_CINEMA_SHOWTIME_CANCELED_DLQ),
                BindingBuilder.bind(bookingShowtimeCanceledDlq).to(cinemaDlx)
                        .with(RabbitMQConstants.RK_CINEMA_SHOWTIME_CANCELED));
    }

    @Bean
    public RetryTemplate cinemaRetryTemplate() {
        RetryTemplate template = new RetryTemplate();
        template.setRetryPolicy(new SimpleRetryPolicy(3));
        ExponentialBackOffPolicy backOff = new ExponentialBackOffPolicy();
        backOff.setInitialInterval(1000L);
        backOff.setMultiplier(2.0);
        backOff.setMaxInterval(10000L);
        template.setBackOffPolicy(backOff);
        return template;
    }

    @Bean
    public MessageRecoverer cinemaMessageRecoverer(RabbitTemplate rabbitTemplate) {
        RepublishMessageRecoverer recoverer =
                new RepublishMessageRecoverer(rabbitTemplate, RabbitMQConstants.EXCHANGE_CINEMA_DLX);
        recoverer.setErrorRoutingKeyPrefix("");
        return recoverer;
    }

    @Bean
    public SimpleRabbitListenerContainerFactory cinemaListenerContainerFactory(
            ConnectionFactory connectionFactory,
            MessageConverter messageConverter,
            @Qualifier("cinemaRetryTemplate")
            RetryTemplate cinemaRetryTemplate,
            @Qualifier("cinemaMessageRecoverer")
            MessageRecoverer cinemaMessageRecoverer) {
        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        factory.setConnectionFactory(connectionFactory);
        factory.setMessageConverter(messageConverter);
        factory.setAdviceChain(RetryInterceptorBuilder.stateless()
                .retryOperations(cinemaRetryTemplate)
                .recoverer(cinemaMessageRecoverer)
                .build());
        return factory;
    }

    @Bean
    public Binding bookingShowtimeCanceledBinding(
            Queue bookingShowtimeCanceledQueue,
            TopicExchange cinemaExchange
    ) {
        return BindingBuilder
                .bind(bookingShowtimeCanceledQueue)
                .to(cinemaExchange)
                .with(RabbitMQConstants.RK_CINEMA_SHOWTIME_CANCELED);
    }
}
