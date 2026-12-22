package com.example.internshipradar.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.rabbit.annotation.EnableRabbit;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.amqp.support.converter.SimpleMessageConverter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@EnableRabbit
@Configuration
@ConditionalOnProperty(prefix = "radar.dispatch", name = "mode", havingValue = "rabbit")
public class RabbitDispatchConfig {

    @Bean
    public MessageConverter radarMessageConverter() {
        return new SimpleMessageConverter();
    }

    @Bean
    public Declarables radarMessagingDeclarables() {
        DirectExchange jobExchange = new DirectExchange(MessagingNames.JOB_EXCHANGE, true, false);
        Queue jobQueue = QueueBuilder.durable(MessagingNames.JOB_QUEUE).build();
        Binding jobBinding = BindingBuilder.bind(jobQueue)
                .to(jobExchange)
                .with(MessagingNames.JOB_ROUTING_KEY);

        DirectExchange notifyExchange = new DirectExchange(MessagingNames.NOTIFY_EXCHANGE, true, false);
        Queue notifyQueue = QueueBuilder.durable(MessagingNames.NOTIFY_QUEUE).build();
        Binding notifyBinding = BindingBuilder.bind(notifyQueue)
                .to(notifyExchange)
                .with(MessagingNames.NOTIFY_ROUTING_KEY);

        return new Declarables(
                jobExchange, jobQueue, jobBinding,
                notifyExchange, notifyQueue, notifyBinding
        );
    }
}
