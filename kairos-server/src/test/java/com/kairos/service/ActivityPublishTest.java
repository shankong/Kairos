package com.kairos.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.kairos.common.GlobalExceptionHandler;
import com.kairos.controller.AdminActivityController;
import com.kairos.entity.Product;
import com.kairos.entity.SeckillActivity;
import com.kairos.mapper.ProductMapper;
import com.kairos.mapper.SeckillActivityMapper;
import com.jayway.jsonpath.JsonPath;

/** 不加测试事务，直接检查 publish 自身的提交和回滚结果。仅在本地开发库运行。 */
@SpringBootTest(properties = {
        "jwt.secret=test-only-jwt-secret-please-change-32bytes",
        "spring.data.redis.host=127.0.0.1",
        "spring.data.redis.database=15",
        "MYSQL_HOST=127.0.0.1"
})
class ActivityPublishTest {
    @Autowired AdminActivityController controller;
    @Autowired ProductMapper products;
    @Autowired SeckillActivityMapper activities;
    @Autowired StringRedisTemplate redis;
    @Autowired JdbcTemplate jdbc;
    @MockitoSpyBean ActivityCacheService cache;

    private MockMvc mvc;
    private Long productId;
    private Long id;
    private String hash;
    private String stock;
    private List<String> ownedKeys;
    private final LocalDateTime start = LocalDateTime.now().plusHours(1).withNano(0);
    private final LocalDateTime end = start.plusHours(2);

    @BeforeEach
    void setup() {
        mvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    private void draft(int available) {
        Product product = new Product();
        product.setName("发布测试商品");
        product.setOriginalPrice(new BigDecimal("99.00"));
        product.setAvailableStock(available);
        product.setStatus(1);
        products.insert(product);
        productId = product.getId();

        SeckillActivity activity = new SeckillActivity();
        activity.setProductId(productId);
        activity.setStatus(0);
        activity.setStock(30);
        activity.setInitialStock(30);
        activity.setSeckillPrice(new BigDecimal("19.90"));
        activity.setStartTime(start);
        activity.setEndTime(end);
        activities.insert(activity);
        id = activity.getId();
        hash = "seckill:activity:" + id;
        stock = "seckill:stock:" + id;
        List<String> keys = List.of(hash, stock, "seckill:bought:" + id);
        assertThat(redis.countExistingKeys(keys)).isZero();
        ownedKeys = keys;
    }

    @AfterEach
    void cleanup() {
        try {
            if (ownedKeys != null) redis.delete(ownedKeys);
        } finally {
            if (id != null) activities.deleteById(id);
            if (productId != null) products.deleteById(productId);
        }
    }

    private void publish(int code) throws Exception {
        mvc.perform(post("/api/admin/activities/{id}/publish", id))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(code));
    }

    private void offline(int code) throws Exception {
        mvc.perform(post("/api/admin/activities/{id}/offline", id))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(code));
    }

    private void assertSettled(int available) {
        assertThat(products.selectById(productId).getAvailableStock()).isEqualTo(available);
        SeckillActivity saved = activities.selectById(id);
        assertThat(saved.getStatus()).isEqualTo(3);
        assertThat(saved.getStock()).isZero();
        assertThat(saved.getInitialStock()).isEqualTo(30);
    }

    @Test
    void offlineReturnsOnlyDatabaseRemainderOnce() throws Exception {
        draft(100);
        publish(0);
        // 模拟已落库的订单，Redis 仍为 30，结算必须使用数据库的 12。
        jdbc.update("UPDATE t_seckill_activity SET stock=12 WHERE id=?", id);
        offline(0);
        assertSettled(82);
        assertThat(redis.countExistingKeys(ownedKeys)).isZero();
        offline(2003);
        assertSettled(82);
        verify(cache).clear(id);
    }

    @Test
    void concurrentOfflineSettlesOnlyOnce() throws Exception {
        draft(100);
        publish(0);
        var startTogether = new CyclicBarrier(2);
        var pool = Executors.newFixedThreadPool(2);
        try {
            Callable<Integer> request = () -> {
                startTogether.await(5, TimeUnit.SECONDS);
                String body = mvc.perform(post("/api/admin/activities/{id}/offline", id))
                        .andReturn().getResponse().getContentAsString();
                return JsonPath.read(body, "$.code");
            };
            var first = pool.submit(request);
            var second = pool.submit(request);
            assertThat(List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(0, 2003);
            assertSettled(100);
            verify(cache).clear(id);
        } finally {
            pool.shutdownNow();
            pool.awaitTermination(5, TimeUnit.SECONDS);
        }
    }

    @Test
    void soldOutWithMissingHashStillClearsStock() throws Exception {
        draft(100);
        publish(0);
        jdbc.update("UPDATE t_seckill_activity SET stock=0 WHERE id=?", id);
        redis.delete(hash);
        offline(0);
        assertSettled(70);
        assertThat(redis.hasKey(stock)).isFalse();
        verify(cache).clear(id);
    }

    @Test
    void draftCannotBeTakenOffline() throws Exception {
        draft(100);
        offline(2003);
        assertDatabase(100, 0);
        verify(cache, never()).clear(anyLong());
    }

    @Test
    void cleanupRetryDoesNotRepeatSettlement() throws Exception {
        draft(100);
        publish(0);
        doThrow(new QueryTimeoutException("模拟清理超时")).doCallRealMethod().when(cache).clear(id);
        offline(0);
        assertSettled(100);
        verify(cache, times(2)).clear(id);
        assertThat(redis.countExistingKeys(ownedKeys)).isZero();
    }

    @Test
    void cleanupFailureCannotUndoSettlement() throws Exception {
        draft(100);
        publish(0);
        doThrow(new QueryTimeoutException("模拟持续清理失败")).when(cache).clear(id);
        offline(9001);
        verify(cache, times(3)).clear(id);
        assertSettled(100);
        offline(2003);
        assertSettled(100);
    }

    private void assertDatabase(int available, int status) {
        assertThat(products.selectById(productId).getAvailableStock()).isEqualTo(available);
        SeckillActivity saved = activities.selectById(id);
        assertThat(saved.getStatus()).isEqualTo(status);
        assertThat(saved.getStock()).isEqualTo(30);
        assertThat(saved.getInitialStock()).isEqualTo(30);
    }

    private String millis(LocalDateTime time) {
        return Long.toString(time.atZone(ZoneId.of("Asia/Shanghai")).toInstant().toEpochMilli());
    }

    @Test
    void exactStockPreheatsBeforeCommitAndEnablesAfterwards() throws Exception {
        draft(30);
        doAnswer(call -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            assertThat(redis.opsForHash().get(hash, "enabled")).isEqualTo("0");
            assertThat(cache.getPublishBatch(id)).isEqualTo(call.getArgument(1, String.class));
            return call.callRealMethod();
        }).when(cache).setEnabled(eq(id), anyString());
        publish(0);
        assertDatabase(0, 1);
        assertThat(redis.opsForHash().entries(hash))
                .containsEntry("productId", productId.toString())
                .containsEntry("productName", "发布测试商品")
                .containsEntry("imageUrl", "")
                .containsEntry("seckillPrice", "19.90")
                .containsEntry("startTime", millis(start))
                .containsEntry("endTime", millis(end))
                .containsEntry("status", "1").containsEntry("enabled", "1");
        assertThat(cache.getPublishBatch(id)).isNotBlank();
        assertThat(redis.opsForValue().get(stock)).isEqualTo("30");
        assertThat(redis.hasKey("seckill:bought:" + id)).isFalse();
        long ttl = Duration.between(LocalDateTime.now(), end.plusHours(1)).toSeconds();
        for (String key : List.of(hash, stock)) {
            assertThat(redis.getExpire(key)).isCloseTo(ttl, within(3L));
        }
    }

    @Test
    void insufficientStockLeavesDraftAndRedisUntouched() throws Exception {
        draft(29);
        publish(2007);
        assertDatabase(29, 0);
        assertThat(redis.countExistingKeys(ownedKeys)).isZero();
        verify(cache, never()).preheat(any(), any(), anyString());
    }

    @Test
    void duplicatePublishDoesNotReserveAgainOrDeleteCache() throws Exception {
        draft(100);
        publish(0);
        String batch = cache.getPublishBatch(id);
        publish(2003);
        assertDatabase(70, 1);
        assertThat(cache.getPublishBatch(id)).isEqualTo(batch);
        assertThat(redis.opsForHash().get(hash, "enabled")).isEqualTo("1");
        assertThat(redis.opsForValue().get(stock)).isEqualTo("30");
    }

    @Test
    void failureAfterRedisWriteRollsBackBothTablesAndClearsOwnKeys() throws Exception {
        draft(100);
        doAnswer(call -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isTrue();
            assertDatabase(70, 1);
            call.callRealMethod();
            assertThat(redis.countExistingKeys(ownedKeys)).isEqualTo(2L);
            throw new QueryTimeoutException("模拟预热写入后超时");
        }).when(cache).preheat(any(), any(), anyString());
        publish(9001);
        assertDatabase(100, 0);
        assertThat(redis.countExistingKeys(ownedKeys)).isZero();
        verify(cache, never()).setEnabled(anyLong(), anyString());
    }

    @Test
    void retryOnlyEnablesAndDoesNotReserveAgain() throws Exception {
        draft(100);
        doThrow(new QueryTimeoutException("模拟首次超时")).doCallRealMethod()
                .when(cache).setEnabled(eq(id), anyString());
        publish(0);
        assertDatabase(70, 1);
        String batch = cache.getPublishBatch(id);
        verify(cache, times(2)).setEnabled(id, batch);
        verify(cache).preheat(any(), any(), anyString());
        assertThat(redis.opsForHash().get(hash, "enabled")).isEqualTo("1");
    }

    @Test
    void exhaustedRetriesKeepCommittedStockAndDisabledCache() throws Exception {
        draft(100);
        doThrow(new QueryTimeoutException("模拟持续超时")).when(cache).setEnabled(eq(id), anyString());
        publish(9001);
        assertDatabase(70, 1);
        String batch = cache.getPublishBatch(id);
        verify(cache, times(3)).setEnabled(id, batch);
        verify(cache, never()).clear(anyLong());
        assertThat(redis.opsForHash().get(hash, "enabled")).isEqualTo("0");
        assertThat(redis.opsForValue().get(stock)).isEqualTo("30");
    }

    @Test
    void unexpectedExceptionAfterCommitMustNotClearCache() throws Exception {
        draft(100);
        doThrow(new IllegalStateException("模拟提交后异常")).when(cache).setEnabled(eq(id), anyString());
        publish(9001);
        assertDatabase(70, 1);
        verify(cache, never()).clear(anyLong());
        assertThat(redis.countExistingKeys(ownedKeys)).isEqualTo(2L);
    }

    @Test
    void rollbackPreservesReplacementBatch() throws Exception {
        draft(100);
        doAnswer(call -> {
            call.callRealMethod();
            redis.opsForHash().put(hash, "publishBatch", "other-batch");
            throw new QueryTimeoutException("模拟缓存已被另一批次替换");
        }).when(cache).preheat(any(), any(), anyString());
        publish(9001);
        assertDatabase(100, 0);
        verify(cache, never()).clear(anyLong());
        assertThat(cache.getPublishBatch(id)).isEqualTo("other-batch");
        assertThat(redis.opsForValue().get(stock)).isEqualTo("30");
    }
}
