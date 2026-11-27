package com.hmdp.config;

import com.hmdp.entity.Shop;
import com.hmdp.service.IShopService;
import com.hmdp.utils.ShopBloomFilterGuard;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.util.List;

/**
 * 启动时把 tb_shop 中已有的商户 id 灌入布隆过滤器。
 * 初始化失败不阻断启动，查询链路会退化为直接查库。
 */
@Component
@Slf4j
public class ShopBloomFilterInitializer implements ApplicationRunner {

    @Resource
    private IShopService shopService;

    @Resource
    private ShopBloomFilterGuard shopBloomFilterGuard;

    @Override
    public void run(ApplicationArguments args) {
        try {
            List<Shop> shops = shopService.list();
            int count = 0;
            for (Shop shop : shops) {
                if (shop.getId() != null) {
                    shopBloomFilterGuard.add(shop.getId());
                    count++;
                }
            }
            shopBloomFilterGuard.markReady();
            log.info("商户布隆过滤器初始化完成，共加载 {} 个商户 id", count);
        } catch (Exception e) {
            log.warn("商户布隆过滤器初始化失败，查询将跳过布隆过滤", e);
        }
    }
}
