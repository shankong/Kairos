package com.kairos.module.activity.controller;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.kairos.common.exception.BusinessException;
import com.kairos.common.exception.GlobalExceptionHandler;
import com.kairos.common.result.ResultCode;
import com.kairos.module.activity.service.ActivityService;

class AdminActivityControllerTest {
    private static final String PATH = "/api/admin/activities";
    private static final String BODY = """
            {"productId":2,"seckillPrice":99,"stock":100,
             "startTime":"2027-01-01 10:00:00","endTime":"2027-01-01 12:00:00"}
            """;
    private final ActivityService service = mock(ActivityService.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        AdminActivityController controller = new AdminActivityController();
        ReflectionTestUtils.setField(controller, "activityService", service);
        mvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @Test
    void publishReturnsEmptySuccess() throws Exception {
        mvc.perform(post(PATH + "/20/publish"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data").value(nullValue()));
        verify(service).publish(20L);
    }

    @Test
    void publishPreservesStockError() throws Exception {
        doThrow(new BusinessException(ResultCode.PRODUCT_STOCK_NOT_ENOUGH)).when(service).publish(20L);
        mvc.perform(post(PATH + "/20/publish"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(2007));
    }

    @Test
    void publishRejectsInvalidId() throws Exception {
        mvc.perform(post(PATH + "/abc/publish")).andExpect(jsonPath("$.code").value(1001));
        verifyNoInteractions(service);
    }

    @Test
    void updateReturnsEmptySuccess() throws Exception {
        mvc.perform(put(PATH + "/10").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data").value(nullValue()));
        verify(service).update(eq(10L), any());
    }

    @Test
    void preservesBusinessError() throws Exception {
        doThrow(new BusinessException(ResultCode.ACTIVITY_STATUS_INVALID))
                .when(service).update(eq(10L), any());
        mvc.perform(put(PATH + "/10").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(jsonPath("$.code").value(2003));
    }

    @Test
    void rejectsInvalidPathAndQueryTypes() throws Exception {
        mvc.perform(put(PATH + "/abc").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(jsonPath("$.code").value(1001))
                .andExpect(jsonPath("$.message").value("参数 id 类型错误"));
        mvc.perform(get(PATH).param("status", "abc"))
                .andExpect(jsonPath("$.code").value(1001))
                .andExpect(jsonPath("$.message").value("参数 status 类型错误"));
        verifyNoInteractions(service);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "{", "{}", "{\"startTime\":\"bad-date\"}"})
    void rejectsMissingMalformedOrInvalidBody(String body) throws Exception {
        mvc.perform(put(PATH + "/10").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(1001))
                .andExpect(jsonPath("$.data").value(nullValue()));
        verifyNoInteractions(service);
    }
}
