package com.hmdp.utils;

import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RBloomFilter;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;

/**
 * 查询前的商户 id 快速判断。
 *
 * 初始化完成前或布隆过滤器异常时一律放行，宁可多查一次数据库，
 * 也不能把正常商户误判为不存在。
 */
@Component
@Slf4j
public class ShopBloomFilterGuard {

    @Resource
    private RBloomFilter<Long> shopBloomFilter;

    private volatile boolean ready;

    public boolean mightContain(Long shopId) {
        if (!ready) {
            return true;
        }
        try {
            return shopBloomFilter.contains(shopId);
        } catch (Exception e) {
            log.warn("布隆过滤器查询失败，降级为直接查库，shopId={}", shopId, e);
            return true;
        }
    }

    public void add(Long shopId) {
        shopBloomFilter.add(shopId);
    }

    public void markReady() {
        this.ready = true;
    }

    public boolean isReady() {
        return ready;
    }
}
