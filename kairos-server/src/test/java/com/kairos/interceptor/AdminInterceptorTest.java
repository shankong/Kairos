package com.kairos.interceptor;

import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.kairos.common.context.UserContext;
import com.kairos.common.exception.GlobalExceptionHandler;
import com.kairos.module.product.controller.AdminProductController;
import com.kairos.module.product.service.ProductService;

/**
 * <p>
 *      管理端权限拦截测试
 *      用 standalone MockMvc 挂上真实 {@link AdminInterceptor}，验证非管理员访问 /api/admin/** 被 1003 拦截。
 *      只测权限拦截器本身，JWT 登录拦截（JwtInterceptor）依赖 Redis 白名单，不在本类覆盖。
 * </p>
 *
 * @author shankong
 * @since 2026-12-11
 */
class AdminInterceptorTest {

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        AdminProductController controller = new AdminProductController();
        // standalone 不启动容器，手动注入 mock 的 service，只关心拦截器是否放行
        ReflectionTestUtils.setField(controller, "productService", mock(ProductService.class));

        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .addInterceptors(new AdminInterceptor())
                .build();
    }

    @AfterEach
    void tearDown() {
        // ThreadLocal 必须清理，避免用例间串号
        UserContext.clear();
    }

    @Test
    void adminRolePasses() throws Exception {
        UserContext.set(1L, 1, "jti-admin");

        mockMvc.perform(get("/api/admin/products"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
    }

    @Test
    void normalUserIsForbidden() throws Exception {
        UserContext.set(2L, 0, "jti-user");

        mockMvc.perform(get("/api/admin/products"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1003));
    }

    @Test
    void anonymousIsForbidden() throws Exception {
        // 不设置 UserContext，模拟未登录 → role 为 null，同样拦截
        mockMvc.perform(get("/api/admin/products"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1003));
    }
}
