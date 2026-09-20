package cn.iocoder.yudao.module.project.service.warranty;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.warranty.vo.ProjectWarrantyRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.delivery.ProjectDeliverySignoffDO;
import cn.iocoder.yudao.module.project.dal.mysql.delivery.ProjectDeliverySignoffMapper;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ProjectWarrantyResponseAssemblerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectWarrantyResponseAssembler assembler;
    @Mock
    private ProjectDeliverySignoffMapper deliverySignoffMapper;
    @Mock
    private AdminUserApi adminUserApi;

    @Test
    void fill_batchesNamesAndCopiesHistoryWithoutChangingStoredValues() {
        ProjectWarrantyRespVO first = response();
        ProjectWarrantyRespVO second = response();
        second.setId(301L);
        Map<String, Object> handling = new LinkedHashMap<>();
        handling.put("operatorUserId", "9007199254740993");
        handling.put("at", "2026-08-31T09:10:00");
        handling.put("content", "实际处理记录");
        handling.put("attachmentRefs", Collections.singletonList("正式附件"));
        Map<String, Object> history = new LinkedHashMap<>();
        history.put("operatorUserId", 31L);
        history.put("action", "OPEN");
        history.put("at", "2026-08-31T09:00:00");
        history.put("content", "故障描述");
        first.setHandlingRecords(Collections.singletonList(handling));
        first.setHistory(Collections.singletonList(history));
        when(deliverySignoffMapper.selectBatchIds(Collections.singletonList(200L))).thenReturn(
                Collections.singletonList(ProjectDeliverySignoffDO.builder()
                        .id(200L).projectId(10L).signoffNo("QS-001").build()));
        Map<Long, AdminUserRespDTO> users = new LinkedHashMap<>();
        users.put(30L, new AdminUserRespDTO().setNickname("售后负责人"));
        users.put(31L, new AdminUserRespDTO().setNickname("故障登记人"));
        users.put(9007199254740993L, new AdminUserRespDTO().setNickname("实际处理人"));
        when(adminUserApi.getUserMap(any())).thenReturn(users);
        PageResult<ProjectWarrantyRespVO> page = new PageResult<>(Arrays.asList(first, second), 50L);

        assertSame(page, assembler.fill(page));

        assertEquals(50L, page.getTotal());
        assertEquals("QS-001", first.getSignoffNo());
        assertEquals("QS-001", second.getSignoffNo());
        assertEquals("售后负责人", first.getResponsibleUserName());
        assertEquals("实际处理人", first.getHandlingRecords().get(0).get("operatorUserName"));
        assertEquals("故障登记人", first.getHistory().get(0).get("operatorUserName"));
        assertEquals("9007199254740993", first.getHandlingRecords().get(0).get("operatorUserId"));
        assertEquals("OPEN", first.getHistory().get(0).get("action"));
        assertEquals("2026-08-31T09:00:00", first.getHistory().get(0).get("at"));
        assertEquals("故障描述", first.getHistory().get(0).get("content"));
        assertFalse(handling.containsKey("operatorUserName"));
        assertFalse(history.containsKey("operatorUserName"));
        assertNotSame(handling, first.getHandlingRecords().get(0));
        assertNotSame(history, first.getHistory().get(0));
        assertEquals(200L, first.getSignoffId());
        assertEquals(30L, first.getResponsibleUserId());
        assertEquals("ACTIVE", first.getWarrantyStatus());
        assertEquals("HANDLING", first.getAfterSaleStatus());
        assertEquals(LocalDate.of(2026, 1, 1), first.getWarrantyStartDate());
        assertEquals(4, first.getVersion());
        verify(deliverySignoffMapper).selectBatchIds(Collections.singletonList(200L));
        verify(adminUserApi).getUserMap(Arrays.asList(30L, 9007199254740993L, 31L));
        verifyNoMoreInteractions(deliverySignoffMapper, adminUserApi);
    }

    @Test
    void fill_missingNamesDoNotExposeIdsOrReplaceOriginalHistory() {
        ProjectWarrantyRespVO response = response();
        Map<String, Object> handling = new LinkedHashMap<>();
        handling.put("operatorUserId", 999L);
        handling.put("content", "处理");
        Map<String, Object> history = new LinkedHashMap<>();
        history.put("action", "CLOSE");
        history.put("at", "2026-08-31T10:00:00");
        response.setHandlingRecords(Collections.singletonList(handling));
        response.setHistory(Collections.singletonList(history));
        when(deliverySignoffMapper.selectBatchIds(any())).thenReturn(Collections.singletonList(
                ProjectDeliverySignoffDO.builder().id(200L).projectId(99L).signoffNo("其它项目签收").build()));
        when(adminUserApi.getUserMap(any())).thenReturn(Collections.emptyMap());

        assembler.fill(response);

        assertNull(response.getSignoffNo());
        assertNull(response.getResponsibleUserName());
        assertNull(response.getHandlingRecords().get(0).get("operatorUserName"));
        assertNull(response.getHistory().get(0).get("operatorUserName"));
        assertEquals(999L, response.getHandlingRecords().get(0).get("operatorUserId"));
        assertEquals("CLOSE", response.getHistory().get(0).get("action"));
    }

    @Test
    void fill_emptyOrUnassociatedRowsDoNotQuery() {
        assembler.fill(Collections.emptyList());
        ProjectWarrantyRespVO response = new ProjectWarrantyRespVO();
        assembler.fill(response);

        assertNull(response.getHandlingRecords());
        assertNull(response.getHistory());
        verifyNoInteractions(deliverySignoffMapper, adminUserApi);
    }

    @Test
    void fill_invalidHistoricalOperatorDoesNotSilentlyBecomeAnotherUser() {
        for (Object value : Arrays.asList("bad-user", new BigDecimal("30.5"), "9223372036854775808")) {
            ProjectWarrantyRespVO response = new ProjectWarrantyRespVO();
            response.setHistory(Collections.singletonList(Collections.singletonMap("operatorUserId", value)));
            assertThrows(IllegalStateException.class, () -> assembler.fill(response));
        }
        verifyNoInteractions(adminUserApi);
    }

    @Test
    void fill_queryFailureIsNotAnEmptySuccess() {
        ProjectWarrantyRespVO response = response();
        IllegalStateException failure = new IllegalStateException("签收查询失败");
        when(deliverySignoffMapper.selectBatchIds(any())).thenThrow(failure);

        assertSame(failure, assertThrows(IllegalStateException.class, () -> assembler.fill(response)));
    }

    private ProjectWarrantyRespVO response() {
        ProjectWarrantyRespVO response = new ProjectWarrantyRespVO();
        response.setId(300L);
        response.setProjectId(10L);
        response.setSignoffId(200L);
        response.setResponsibleUserId(30L);
        response.setWarrantyStatus("ACTIVE");
        response.setAfterSaleStatus("HANDLING");
        response.setWarrantyStartDate(LocalDate.of(2026, 1, 1));
        response.setVersion(4);
        return response;
    }
}
