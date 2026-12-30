package com.dawn.common.infra.redis.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

/**
 * Listens on Redis Pub/Sub channel {@link TwoTierCache#INVALIDATION_CHANNEL} and drops evicted keys
 * from this node's local Caffeine L1 cache so every replica stays consistent immediately.
 */
@Component
@Slf4j
public class TwoTierCacheInvalidationListener implements InitializingBean {

    private final ObjectProvider<RedisMessageListenerContainer> containerProvider;
    private final TwoTierCache twoTierCache;

    public TwoTierCacheInvalidationListener(
            ObjectProvider<RedisMessageListenerContainer> containerProvider,
            TwoTierCache twoTierCache) {
        this.containerProvider = containerProvider;
        this.twoTierCache = twoTierCache;
    }

    @Override
    public void afterPropertiesSet() {
        RedisMessageListenerContainer container = containerProvider.getIfAvailable();
        if (container == null) {
            return;
        }
        container.addMessageListener(
                (message, pattern) -> {
                    String key = new String(message.getBody(), StandardCharsets.UTF_8);
                    twoTierCache.invalidateLocal(key);
                },
                new ChannelTopic(TwoTierCache.INVALIDATION_CHANNEL));
        log.info("Registered TwoTierCache L1 invalidation listener on {}", TwoTierCache.INVALIDATION_CHANNEL);
    }
}
