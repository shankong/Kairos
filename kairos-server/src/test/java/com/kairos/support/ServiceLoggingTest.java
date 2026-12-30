package com.kairos.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import com.kairos.common.context.UserContext;
import com.kairos.common.exception.BusinessException;
import com.kairos.common.result.ResultCode;
import com.kairos.module.activity.dto.ActivitySaveRequest;
import com.kairos.module.activity.entity.SeckillActivity;
import com.kairos.module.activity.mapper.SeckillActivityMapper;
import com.kairos.module.activity.service.impl.ActivityServiceImpl;
import com.kairos.module.product.dto.ProductSaveRequest;
import com.kairos.module.product.entity.Product;
import com.kairos.module.product.mapper.ProductMapper;
import com.kairos.module.product.service.impl.ProductServiceImpl;

@ExtendWith({MockitoExtension.class, OutputCaptureExtension.class})
class ServiceLoggingTest {
    @Mock ProductMapper products;
    @Mock SeckillActivityMapper activities;
    @InjectMocks ProductServiceImpl productService;
    @InjectMocks ActivityServiceImpl activityService;

    @BeforeEach
    void login() {
        UserContext.set(42L, 1, "private-session");
    }

    @AfterEach
    void logout() {
        UserContext.clear();
    }

    @Test
    void successfulInsertUsesGeneratedIdAndOmitsRequestText(CapturedOutput output) {
        ProductSaveRequest request = new ProductSaveRequest();
        request.setName("private-name");
        when(products.insert(any(Product.class))).thenAnswer(call -> {
            call.getArgument(0, Product.class).setId(7L);
            return 1;
        });
        assertThat(productService.create(request)).isEqualTo(7L);
        assertThat(output.getAll()).contains("添加商品成功", "operatorId=42", "productId=7")
                .doesNotContain("private-name", "private-session");
    }

    @Test
    void zeroRowsNeverLogProductSuccess(CapturedOutput output) {
        when(products.selectById(7L)).thenReturn(new Product());
        ProductSaveRequest request = new ProductSaveRequest();
        request.setName("private-name");
        // Mockito 的 int 默认值为 0，模拟数据库未写入任何行。
        assertThrows(BusinessException.class, () -> productService.create(request));
        assertThrows(BusinessException.class, () -> productService.update(7L, request));
        assertThrows(BusinessException.class, () -> productService.delete(7L));
        assertThat(output.getAll()).contains("添加商品失败", "更改商品失败", "删除商品失败",
                "operatorId=42", "productId=7", "rows=0").doesNotContain("商品成功", "private-name");
    }

    @Test
    void productUpdateLogsCauseAndIdentifiers(CapturedOutput output) {
        when(products.selectById(7L)).thenReturn(new Product());
        when(products.updateById(any(Product.class))).thenThrow(new IllegalStateException("write failed"));
        BusinessException error = assertThrows(BusinessException.class,
                () -> productService.update(7L, new ProductSaveRequest()));
        assertThat(error.getResultCode()).isEqualTo(ResultCode.SYSTEM_ERROR);
        assertThat(output.getAll()).contains("operatorId=42", "productId=7", "IllegalStateException: write failed")
                .doesNotContain("更改商品成功", "private-session");
    }

    @Test
    void activityWriteFailureIncludesProductAndOperator(CapturedOutput output) {
        when(products.selectById(7L)).thenReturn(new Product());
        ActivitySaveRequest request = new ActivitySaveRequest();
        request.setProductId(7L);
        request.setStock(100);
        request.setStartTime(LocalDateTime.now());
        request.setEndTime(request.getStartTime().plusHours(1));
        when(activities.insert(any(SeckillActivity.class))).thenReturn(0)
                .thenThrow(new IllegalStateException("insert failed"));
        for (int attempt = 0; attempt < 2; attempt++) {
            BusinessException error = assertThrows(BusinessException.class, () -> activityService.create(request));
            assertThat(error.getResultCode()).isEqualTo(ResultCode.SYSTEM_ERROR);
        }
        assertThat(output.getAll()).contains("operatorId=42", "productId=7", "rows=0",
                "IllegalStateException: insert failed").doesNotContain("创建秒杀活动成功", "private-session");
    }
}
