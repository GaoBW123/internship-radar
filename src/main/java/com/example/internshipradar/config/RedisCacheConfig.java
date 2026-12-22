package com.example.internshipradar.config;

import com.example.internshipradar.service.JobPageCacheService;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

import java.nio.charset.StandardCharsets;

@Configuration
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "radar.cache", name = "enabled", havingValue = "true", matchIfMissing = true)
public class RedisCacheConfig {

    @Bean
    public RedisMessageListenerContainer radarCacheInvalidationContainer(
            RedisConnectionFactory connectionFactory,
            JobPageCacheService jobPageCacheService) {
        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(connectionFactory);
        container.addMessageListener((message, pattern) ->
                jobPageCacheService.onInvalidationMessage(
                        new String(message.getBody(), StandardCharsets.UTF_8)),
                new ChannelTopic(JobPageCacheService.INVALIDATION_CHANNEL));
        return container;
    }
}
