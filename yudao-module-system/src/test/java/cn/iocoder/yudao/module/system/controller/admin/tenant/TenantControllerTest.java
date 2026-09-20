package cn.iocoder.yudao.module.system.controller.admin.tenant;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.system.service.tenant.TenantService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigInteger;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.stream.Stream;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.system.enums.ErrorCodeConstants.TENANT_CAN_NOT_DELETE;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class TenantControllerTest {

    @Mock
    private TenantService tenantService;

    @InjectMocks
    private TenantController tenantController;

    private MockMvc mockMvc;

    @BeforeEach
    void setUpMockMvc() throws Exception {
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mockMvc = MockMvcBuilders.standaloneSetup(tenantController)
                .setValidator(validator)
                .setMessageConverters(new MappingJackson2HttpMessageConverter(JsonUtils.getObjectMapper()))
                .build();
    }

    @Test
    void deleteTenant_propagatesBusinessRejection() {
        ServiceException expected = exception(TENANT_CAN_NOT_DELETE);
        doThrow(expected).when(tenantService).deleteTenant(1L);

        ServiceException actual = assertThrows(ServiceException.class,
                () -> tenantController.deleteTenant(1L));

        assertSame(expected, actual);
    }

    @Test
    void deleteTenantList_propagatesBusinessRejection() {
        ServiceException expected = exception(TENANT_CAN_NOT_DELETE);
        doThrow(expected).when(tenantService).deleteTenantList(Arrays.asList(1L, 2L));

        ServiceException actual = assertThrows(ServiceException.class,
                () -> tenantController.deleteTenantList(Arrays.asList(1L, 2L)));

        assertSame(expected, actual);
    }

    @Test
    void createTenant_contactName30_succeeds() throws Exception {
        when(tenantService.createTenant(any())).thenReturn(1L);

        mockMvc.perform(post("/system/tenant/create").contentType(MediaType.APPLICATION_JSON)
                        .content(createJson(repeat("a", 30), 1_893_456_000_000L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", is(1)));

        verify(tenantService).createTenant(argThat(req -> req.getContactName().length() == 30));
    }

    @Test
    void createTenant_contactName31_rejectedBeforeService() throws Exception {
        mockMvc.perform(post("/system/tenant/create").contentType(MediaType.APPLICATION_JSON)
                        .content(createJson(repeat("a", 31), 1_893_456_000_000L)))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(tenantService);
    }

    @ParameterizedTest
    @MethodSource("validExpireTimes")
    void createTenant_validEpochExpireTime_succeeds(Object expireTime) throws Exception {
        when(tenantService.createTenant(any())).thenReturn(1L);

        mockMvc.perform(post("/system/tenant/create").contentType(MediaType.APPLICATION_JSON)
                        .content(createJson(repeat("a", 1), expireTime)))
                .andExpect(status().isOk());

        verify(tenantService).createTenant(any());
    }

    static Stream<Object> validExpireTimes() {
        return Stream.of(1_893_456_000_000L, "1893456000000");
    }

    @ParameterizedTest
    @MethodSource("invalidExpireTimes")
    void createTenant_invalidExpireTime_rejectedBeforeService(Object expireTime) throws Exception {
        mockMvc.perform(post("/system/tenant/create").contentType(MediaType.APPLICATION_JSON)
                        .content(createJson(repeat("a", 1), expireTime)))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(tenantService);
    }

    static Stream<Object> invalidExpireTimes() {
        return Stream.of("2029-12-31T00:00:00", "not-a-number", "", -1L,
                "9223372036854775808", new BigInteger("9223372036854775808"));
    }

    private static String createJson(String contactName, Object expireTime) {
        LinkedHashMap<String, Object> body = new LinkedHashMap<>();
        body.put("name", "tenant");
        body.put("contactName", contactName);
        body.put("status", 0);
        body.put("packageId", 100L);
        body.put("expireTime", expireTime);
        body.put("accountCount", 1);
        body.put("username", "user1");
        body.put("password", "pass1");
        return JsonUtils.toJsonString(body);
    }

    private static String repeat(String value, int count) {
        return String.join("", java.util.Collections.nCopies(count, value));
    }

}
