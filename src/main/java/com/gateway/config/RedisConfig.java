package com.gateway.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.ReactiveRedisConnectionFactory;
import org.springframework.data.redis.core.ReactiveRedisTemplate;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.data.redis.serializer.StringRedisSerializer;

// @Configuration tells Spring: "this class creates Beans"
// Spring will call the @Bean methods and manage the returned objects
@Configuration
public class RedisConfig {

    // @Bean tells Spring: "call this method and store the result as a managed bean"
    // ReactiveRedisConnectionFactory is auto-created by Spring from application.yml
    // (host: localhost, port: 6379) — we just receive it as a parameter here
    @Bean
    public ReactiveRedisTemplate<String, String> reactiveRedisTemplate(
            ReactiveRedisConnectionFactory factory) {

        // StringRedisSerializer: converts Java String ↔ bytes for Redis storage
        // Redis stores bytes internally, not Strings. This serializer handles that.
        StringRedisSerializer serializer = new StringRedisSerializer();

        // Tell the template to use String serialization for both key and value
        // Key example:   "rate_limit:alice"
        // Value example: "1743850123456"  (timestamp as string)
        RedisSerializationContext<String, String> context =
                RedisSerializationContext.<String, String>newSerializationContext(serializer)
                        .value(serializer)
                        .build();

        // This bean is injected into RateLimiterService via constructor injection
        return new ReactiveRedisTemplate<>(factory, context);
    }
}
