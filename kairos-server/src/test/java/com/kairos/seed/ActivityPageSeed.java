package com.kairos.seed;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import com.kairos.common.result.PageQuery;
import com.kairos.module.activity.entity.SeckillActivity;
import com.kairos.module.activity.mapper.SeckillActivityMapper;
import com.kairos.module.activity.service.ActivityService;
import com.kairos.module.product.mapper.ProductMapper;

/**
 * 本地活动分页联调数据，仅写 MySQL，不执行发布及 Redis 预热。
 * 显式运行 mvn -Dtest=ActivityPageSeed -DseedActivities=true test 才会提交数据。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:mysql://127.0.0.1:3306/kairos_db?serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true"
})
@ActiveProfiles("dev")
@EnabledIfSystemProperty(named = "seedActivities", matches = "true")
class ActivityPageSeed {

    @Autowired
    private TransactionTemplate transaction;
    @Autowired
    private ProductMapper productMapper;
    @Autowired
    private SeckillActivityMapper activityMapper;
    @Autowired
    private ActivityService activityService;

    @Test
    void seedTenActivitiesForPageQueries() {
        transaction.executeWithoutResult(tx -> {
            assertEquals(0L, activityMapper.selectCount(null), "活动表非空，跳过重复写入");
            var product = productMapper.selectById(1L);
            assertNotNull(product);
            assertEquals(1, product.getStatus());

            LocalDateTime now = LocalDateTime.now().truncatedTo(ChronoUnit.HOURS);
            List<Integer> statuses = List.of(0, 1, 2, 3, 0, 1, 2, 3, 0, 0);
            for (int i = 0; i < statuses.size(); i++) {
                int status = statuses.get(i);
                LocalDateTime start = status >= 2 ? now.minusDays(i + 1) : now.plusDays(i + 1);
                SeckillActivity activity = new SeckillActivity();
                activity.setProductId(product.getId());
                activity.setSeckillPrice(BigDecimal.valueOf(9900 + i * 500, 2));
                activity.setInitialStock(100 + i * 10);
                activity.setStock(activity.getInitialStock());
                activity.setStartTime(start);
                activity.setEndTime(start.plusHours(2));
                activity.setStatus(status);
                assertEquals(1, activityMapper.insert(activity));
            }

            // 在提交前验证默认分页和组合筛选，断言失败时整批回滚。
            PageQuery query = new PageQuery();
            var page = activityService.page(query, null, null);
            assertEquals(10L, page.getTotal());
            assertEquals(10, page.getList().size());
            page.getList().forEach(row -> assertEquals(product.getName(), row.getProductName()));
            assertEquals(4L, activityService.page(query, product.getId(), 0).getTotal());
            for (int status = 1; status <= 3; status++) {
                assertEquals(2L, activityService.page(query, product.getId(), status).getTotal());
            }
        });
    }
}
