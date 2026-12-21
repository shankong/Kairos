package com.kairos.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doAnswer;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.apache.ibatis.session.SqlSession;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.annotation.Transactional;

import com.kairos.common.BusinessException;
import com.kairos.common.ResultCode;
import com.kairos.dto.ActivitySaveRequest;
import com.kairos.entity.Product;
import com.kairos.entity.SeckillActivity;
import com.kairos.mapper.ProductMapper;
import com.kairos.mapper.SeckillActivityMapper;

/** 每个用例只操作自己插入的数据，测试结束后回滚。 */
@SpringBootTest(properties = {
        "jwt.secret=test-only-jwt-secret-please-change-32bytes",
        "spring.data.redis.database=15"
})
@Transactional
@ExtendWith(OutputCaptureExtension.class)
class ActivityUpdateTest {
    @Autowired ActivityService service;
    @Autowired SeckillActivityMapper activities;
    @Autowired SqlSession session;
    @MockitoSpyBean ProductMapper products;

    private Long id;
    private Product replacement;
    private ActivitySaveRequest req;

    private Product product(String name) {
        Product product = new Product();
        product.setName(name);
        product.setOriginalPrice(new BigDecimal("199.00"));
        product.setStatus(1);
        products.insert(product);
        return product;
    }

    @BeforeEach
    void prepareDraft() {
        LocalDateTime start = LocalDateTime.now().plusDays(1).withNano(0);
        SeckillActivity draft = new SeckillActivity();
        draft.setProductId(product("原商品").getId());
        draft.setStock(100);
        draft.setInitialStock(100);
        draft.setSeckillPrice(new BigDecimal("99.00"));
        draft.setStartTime(start);
        draft.setEndTime(start.plusHours(1));
        draft.setStatus(0);
        activities.insert(draft);
        id = draft.getId();

        replacement = product("新商品");
        req = new ActivitySaveRequest();
        req.setProductId(replacement.getId());
        req.setStock(200);
        req.setSeckillPrice(new BigDecimal("79.90"));
        req.setStartTime(start.plusDays(1));
        req.setEndTime(start.plusDays(1).plusHours(2));
    }

    private SeckillActivity reload() {
        session.clearCache();
        return activities.selectById(id);
    }

    private void changeStatus(int status) {
        SeckillActivity change = new SeckillActivity();
        change.setId(id);
        change.setStatus(status);
        assertThat(activities.updateById(change)).isOne();
    }

    private void expectRejected(ResultCode code) {
        SeckillActivity before = reload();
        BusinessException error = assertThrows(BusinessException.class, () -> service.update(id, req));
        assertThat(error.getResultCode()).isEqualTo(code);
        assertThat(reload()).isEqualTo(before);
    }

    @Test
    void updateDraft() {
        service.update(id, req);
        SeckillActivity saved = reload();
        assertThat(saved.getStatus()).isZero();
        assertThat(saved.getSeckillPrice()).isEqualByComparingTo(req.getSeckillPrice());
        assertThat(saved.getStartTime()).isEqualTo(req.getStartTime());
        assertThat(saved.getEndTime()).isEqualTo(req.getEndTime());
    }

    @Test
    void missingActivity() {
        activities.deleteById(id);
        expectRejected(ResultCode.ACTIVITY_NOT_FOUND);
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3})
    void rejectNonDraft(int status) {
        changeStatus(status);
        expectRejected(ResultCode.ACTIVITY_STATUS_INVALID);
    }

    @Test
    void missingProduct() {
        products.deleteById(req.getProductId());
        expectRejected(ResultCode.PRODUCT_NOT_FOUND);
    }

    @Test
    void zeroStock() {
        req.setStock(0);
        expectRejected(ResultCode.ACTIVITY_STOCK_INVALID);
    }

    @Test
    void invalidTime() {
        req.setEndTime(req.getStartTime().minusMinutes(1));
        expectRejected(ResultCode.ACTIVITY_TIME_INVALID);
    }

    @Test
    void replaceProduct() {
        service.update(id, req);
        assertThat(reload().getProductId()).isEqualTo(req.getProductId());
    }

    @Test
    void resetBothStocks() {
        service.update(id, req);
        SeckillActivity saved = reload();
        assertThat(saved.getStock()).isEqualTo(req.getStock());
        assertThat(saved.getInitialStock()).isEqualTo(req.getStock());
    }

    @Test
    void logSavedValues(CapturedOutput output) {
        service.update(id, req);
        SeckillActivity saved = reload();
        String expected = "activityId=" + id + ", productId=" + saved.getProductId()
                + ", stock=" + saved.getStock();
        assertThat(output.getAll().lines().filter(line -> line.contains("更改秒杀活动成功")).toList())
                .anyMatch(line -> line.contains(expected), expected);
    }

    @Test
    void publishedBetweenReadAndWrite(CapturedOutput output) {
        // 在查商品时模拟发布已经完成，实际 UPDATE 仍由 MySQL 执行。
        SeckillActivity before = reload();
        doAnswer(call -> {
            changeStatus(1);
            return replacement;
        }).when(products).selectById(req.getProductId());

        Throwable error = org.assertj.core.api.Assertions.catchThrowable(() -> service.update(id, req));
        SeckillActivity saved = reload();
        assertAll(
                () -> assertThat(saved.getStatus()).isOne(),
                () -> assertThat(saved).usingRecursiveComparison()
                        .ignoringFields("status", "updateTime").isEqualTo(before),
                () -> assertThat(error).isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getResultCode()).isEqualTo(ResultCode.ACTIVITY_STATUS_INVALID)),
                () -> assertThat(output.getAll().lines().filter(line -> line.contains("更改秒杀活动成功")).toList())
                        .isEmpty());
    }
}
