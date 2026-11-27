package com.hmdp.config;

import org.redisson.api.RBloomFilter;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 商户 id 布隆过滤器。预期容量与误判率可配置，已存在的过滤器不会被重建。
 */
@Configuration
public class BloomFilterConfig {

    public static final String SHOP_BLOOM_FILTER = "bloom:shop";

    @Bean
    public RBloomFilter<Long> shopBloomFilter(
            RedissonClient redissonClient,
            @Value("${hmdp.bloom.shop.expected-insertions:10000}") long expectedInsertions,
            @Value("${hmdp.bloom.shop.false-probability:0.01}") double falseProbability) {
        RBloomFilter<Long> bloomFilter = redissonClient.getBloomFilter(SHOP_BLOOM_FILTER);
        bloomFilter.tryInit(expectedInsertions, falseProbability);
        return bloomFilter;
    }
}
