package com.dawn.notification.config;

import com.dawn.common.core.constant.RabbitMQConstants;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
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
public class RabbitConfig {

    @Bean
    public TopicExchange exchange() {
        return new TopicExchange(RabbitMQConstants.EXCHANGE_NOTIFICATION);
    }

    @Bean
    public DirectExchange notificationDlx() {
        return new DirectExchange(RabbitMQConstants.EXCHANGE_NOTIFICATION_DLX, true, false);
    }

    @Bean
    public Queue queueNotify() {
        return notificationQueue(RabbitMQConstants.QUEUE_NOTIFICATION_RESERVATION_COMPLETED,
                RabbitMQConstants.QUEUE_NOTIFICATION_RESERVATION_COMPLETED_DLQ);
    }

    @Bean
    public Queue queueNotifyDlq() {
        return QueueBuilder.durable(RabbitMQConstants.QUEUE_NOTIFICATION_RESERVATION_COMPLETED_DLQ).build();
    }

    @Bean
    public Binding bindingNotify(Queue queueNotify, TopicExchange exchange) {
        return BindingBuilder
                .bind(queueNotify)
                .to(exchange)
                .with(RabbitMQConstants.RK_NOTIFICATION_RESERVATION_COMPLETED);
    }


    @Bean
    public Queue queueDashboard() {
        return notificationQueue(RabbitMQConstants.QUEUE_DASHBOARD, RabbitMQConstants.QUEUE_DASHBOARD_DLQ);
    }

    @Bean
    public Queue queueDashboardDlq() {
        return QueueBuilder.durable(RabbitMQConstants.QUEUE_DASHBOARD_DLQ).build();
    }

    @Bean
    public Binding bindingDashboard(Queue queueDashboard, TopicExchange exchange) {
        return BindingBuilder
                .bind(queueDashboard)
                .to(exchange)
                .with(RabbitMQConstants.RK_DASHBOARD_REFRESH);
    }

    @Bean
    public Queue queueEmailVerification() {
        return notificationQueue(RabbitMQConstants.QUEUE_NOTIFICATION_EMAIL_VERIFICATION,
                RabbitMQConstants.QUEUE_NOTIFICATION_EMAIL_VERIFICATION_DLQ);
    }

    @Bean
    public Queue queueEmailVerificationDlq() {
        return QueueBuilder.durable(RabbitMQConstants.QUEUE_NOTIFICATION_EMAIL_VERIFICATION_DLQ).build();
    }

    @Bean
    public Binding bindingEmailVerification(Queue queueEmailVerification, TopicExchange exchange) {
        return BindingBuilder
                .bind(queueEmailVerification)
                .to(exchange)
                .with(RabbitMQConstants.RK_NOTIFICATION_EMAIL_VERIFICATION);
    }

    @Bean
    public Queue queuePasswordReset() {
        return notificationQueue(RabbitMQConstants.QUEUE_NOTIFICATION_PASSWORD_RESET,
                RabbitMQConstants.QUEUE_NOTIFICATION_PASSWORD_RESET_DLQ);
    }

    @Bean
    public Queue queuePasswordResetDlq() {
        return QueueBuilder.durable(RabbitMQConstants.QUEUE_NOTIFICATION_PASSWORD_RESET_DLQ).build();
    }

    @Bean
    public Binding bindingPasswordReset(Queue queuePasswordReset, TopicExchange exchange) {
        return BindingBuilder
                .bind(queuePasswordReset)
                .to(exchange)
                .with(RabbitMQConstants.RK_NOTIFICATION_PASSWORD_RESET);
    }

    @Bean
    public Queue queueShowtimeCanceled() {
        return notificationQueue(RabbitMQConstants.QUEUE_NOTIFICATION_SHOWTIME_CANCELED,
                RabbitMQConstants.QUEUE_NOTIFICATION_SHOWTIME_CANCELED_DLQ);
    }

    @Bean
    public Queue queueShowtimeCanceledDlq() {
        return QueueBuilder.durable(RabbitMQConstants.QUEUE_NOTIFICATION_SHOWTIME_CANCELED_DLQ).build();
    }

    @Bean
    public Binding bindingShowtimeCanceled(Queue queueShowtimeCanceled, TopicExchange exchange) {
        return BindingBuilder
                .bind(queueShowtimeCanceled)
                .to(exchange)
                .with(RabbitMQConstants.RK_NOTIFICATION_SHOWTIME_CANCELED);
    }

    @Bean
    public Queue queueWaitlistAvailable() {
        return notificationQueue(RabbitMQConstants.QUEUE_NOTIFICATION_WAITLIST_AVAILABLE,
                RabbitMQConstants.QUEUE_NOTIFICATION_WAITLIST_AVAILABLE_DLQ);
    }

    @Bean
    public Queue queueWaitlistAvailableDlq() {
        return QueueBuilder.durable(RabbitMQConstants.QUEUE_NOTIFICATION_WAITLIST_AVAILABLE_DLQ).build();
    }

    @Bean
    public Binding bindingWaitlistAvailable(Queue queueWaitlistAvailable, TopicExchange exchange) {
        return BindingBuilder
                .bind(queueWaitlistAvailable)
                .to(exchange)
                .with(RabbitMQConstants.RK_NOTIFICATION_WAITLIST_AVAILABLE);
    }

    @Bean
    public Declarables notificationDlqBindings(
            @Qualifier("queueNotifyDlq")
            Queue queueNotifyDlq,
            @Qualifier("queueDashboardDlq")
            Queue queueDashboardDlq,
            @Qualifier("queueEmailVerificationDlq")
            Queue queueEmailVerificationDlq,
            @Qualifier("queuePasswordResetDlq")
            Queue queuePasswordResetDlq,
            @Qualifier("queueShowtimeCanceledDlq")
            Queue queueShowtimeCanceledDlq,
            @Qualifier("queueWaitlistAvailableDlq")
            Queue queueWaitlistAvailableDlq,
            @Qualifier("notificationDlx")
            DirectExchange notificationDlx) {
        return new Declarables(
                deadLetterBinding(queueNotifyDlq, notificationDlx,
                        RabbitMQConstants.QUEUE_NOTIFICATION_RESERVATION_COMPLETED_DLQ),
                deadLetterBinding(queueNotifyDlq, notificationDlx,
                        RabbitMQConstants.RK_NOTIFICATION_RESERVATION_COMPLETED),
                deadLetterBinding(queueDashboardDlq, notificationDlx, RabbitMQConstants.QUEUE_DASHBOARD_DLQ),
                deadLetterBinding(queueDashboardDlq, notificationDlx, RabbitMQConstants.RK_DASHBOARD_REFRESH),
                deadLetterBinding(queueEmailVerificationDlq, notificationDlx,
                        RabbitMQConstants.QUEUE_NOTIFICATION_EMAIL_VERIFICATION_DLQ),
                deadLetterBinding(queueEmailVerificationDlq, notificationDlx,
                        RabbitMQConstants.RK_NOTIFICATION_EMAIL_VERIFICATION),
                deadLetterBinding(queuePasswordResetDlq, notificationDlx,
                        RabbitMQConstants.QUEUE_NOTIFICATION_PASSWORD_RESET_DLQ),
                deadLetterBinding(queuePasswordResetDlq, notificationDlx,
                        RabbitMQConstants.RK_NOTIFICATION_PASSWORD_RESET),
                deadLetterBinding(queueShowtimeCanceledDlq, notificationDlx,
                        RabbitMQConstants.QUEUE_NOTIFICATION_SHOWTIME_CANCELED_DLQ),
                deadLetterBinding(queueShowtimeCanceledDlq, notificationDlx,
                        RabbitMQConstants.RK_NOTIFICATION_SHOWTIME_CANCELED),
                deadLetterBinding(queueWaitlistAvailableDlq, notificationDlx,
                        RabbitMQConstants.QUEUE_NOTIFICATION_WAITLIST_AVAILABLE_DLQ),
                deadLetterBinding(queueWaitlistAvailableDlq, notificationDlx,
                        RabbitMQConstants.RK_NOTIFICATION_WAITLIST_AVAILABLE));
    }

    @Bean
    public RetryTemplate notificationRetryTemplate() {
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
    public MessageRecoverer notificationMessageRecoverer(RabbitTemplate rabbitTemplate) {
        RepublishMessageRecoverer recoverer =
                new RepublishMessageRecoverer(rabbitTemplate, RabbitMQConstants.EXCHANGE_NOTIFICATION_DLX);
        recoverer.setErrorRoutingKeyPrefix("");
        return recoverer;
    }

    @Bean
    public SimpleRabbitListenerContainerFactory notificationListenerContainerFactory(
            ConnectionFactory connectionFactory,
            MessageConverter messageConverter,
            @Qualifier("notificationRetryTemplate")
            RetryTemplate notificationRetryTemplate,
            @Qualifier("notificationMessageRecoverer")
            MessageRecoverer notificationMessageRecoverer) {
        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        factory.setConnectionFactory(connectionFactory);
        factory.setMessageConverter(messageConverter);
        factory.setAdviceChain(RetryInterceptorBuilder.stateless()
                .retryOperations(notificationRetryTemplate)
                .recoverer(notificationMessageRecoverer)
                .build());
        return factory;
    }

    private Queue notificationQueue(String queueName, String deadLetterRoutingKey) {
        return QueueBuilder.durable(queueName)
                .withArgument("x-dead-letter-exchange", RabbitMQConstants.EXCHANGE_NOTIFICATION_DLX)
                .withArgument("x-dead-letter-routing-key", deadLetterRoutingKey)
                .build();
    }

    private Binding deadLetterBinding(Queue queue, DirectExchange exchange, String routingKey) {
        return BindingBuilder.bind(queue).to(exchange).with(routingKey);
    }
}
