package com.kairos.module.product.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import com.kairos.common.exception.GlobalExceptionHandler;
import com.kairos.common.result.PageQuery;
import com.kairos.common.result.PageResult;
import com.kairos.module.product.dto.ProductSaveRequest;
import com.kairos.module.product.service.ProductService;
import com.kairos.module.product.vo.ProductVO;

/**
 * <p>
 *      商品管理 Controller 层测试
 *      用 standalone MockMvc 隔离 Web 层，重点验证参数绑定（查询串 → PageQuery、JSON → 请求体）、
 *      {@code @Valid} 校验和统一 Result 包装，不依赖 Spring 容器 / MySQL / Redis
 * </p>
 *
 * @author shankong
 * @since 2026-12-11
 */
class AdminProductControllerTest {

    private MockMvc mockMvc;

    private final ProductService productService = mock(ProductService.class);

    @BeforeEach
    void setUp() {
        AdminProductController controller = new AdminProductController();
        ReflectionTestUtils.setField(controller, "productService", productService);

        // 手动装配 @Valid 依赖的 JSR-380 校验器
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();

        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .build();
    }

    @Test
    void pageBindsQueryAndKeyword() throws Exception {
        ProductVO vo = ProductVO.builder().id(1L).name("苹果手机").build();
        when(productService.page(org.mockito.ArgumentMatchers.any(PageQuery.class), eq("苹果")))
                .thenReturn(PageResult.of(List.of(vo), 1L, 2L, 5L));

        mockMvc.perform(get("/api/admin/products")
                        .param("page", "2")
                        .param("size", "5")
                        .param("keyword", "苹果"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.page").value(2))
                .andExpect(jsonPath("$.data.size").value(5))
                .andExpect(jsonPath("$.data.list[0].name").value("苹果手机"));

        ArgumentCaptor<PageQuery> captor = ArgumentCaptor.forClass(PageQuery.class);
        verify(productService).page(captor.capture(), eq("苹果"));
        assertEquals(2, captor.getValue().getPage());
        assertEquals(5, captor.getValue().getSize());
    }

    @Test
    void createBindsJsonBodyAndReturnsId() throws Exception {
        when(productService.create(org.mockito.ArgumentMatchers.any(ProductSaveRequest.class)))
                .thenReturn(123L);

        mockMvc.perform(post("/api/admin/products")
                        .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"苹果手机\",\"subtitle\":\"旗舰\",\"originalPrice\":6999.00,\"availableStock\":100,\"status\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data").value(123));

        ArgumentCaptor<ProductSaveRequest> captor = ArgumentCaptor.forClass(ProductSaveRequest.class);
        verify(productService).create(captor.capture());
        assertEquals("苹果手机", captor.getValue().getName());
        assertEquals(0, captor.getValue().getOriginalPrice().compareTo(new BigDecimal("6999.00")));
        assertEquals(1, captor.getValue().getStatus());
    }

    @Test
    void createBlankNameReturnsParamError() throws Exception {
        // 缺少 name 应被 @Valid 拦截，返回参数错误码 1001
        mockMvc.perform(post("/api/admin/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\",\"originalPrice\":6999.00}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1001));
    }

    @Test
    void createMissingOriginalPriceReturnsParamError() throws Exception {
        // 缺少 originalPrice（@NotNull）应返回参数错误码 1001
        mockMvc.perform(post("/api/admin/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"苹果手机\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1001));
    }

    @Test
    void updateBindsPathIdAndBody() throws Exception {
        mockMvc.perform(put("/api/admin/products/{id}", 7L)
                        .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"新名字\",\"originalPrice\":199.00,\"availableStock\":100}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        ArgumentCaptor<ProductSaveRequest> captor = ArgumentCaptor.forClass(ProductSaveRequest.class);
        verify(productService).update(eq(7L), captor.capture());
        assertEquals("新名字", captor.getValue().getName());
    }

    @Test
    void deleteBindsPathId() throws Exception {
        mockMvc.perform(delete("/api/admin/products/{id}", 7L))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        verify(productService).delete(7L);
    }
}
