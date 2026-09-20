package cn.iocoder.yudao.module.project.service.delivery;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.delivery.vo.ProjectDeliverySignoffRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductOutboundDO;
import cn.iocoder.yudao.module.project.dal.dataobject.operationlog.ProjectOperationLogDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductOutboundMapper;
import cn.iocoder.yudao.module.project.dal.mysql.operationlog.ProjectOperationLogMapper;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ProjectDeliverySignoffResponseAssemblerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectDeliverySignoffResponseAssembler assembler;
    @Mock
    private ProjectProductOutboundMapper productOutboundMapper;
    @Mock
    private ProjectOperationLogMapper operationLogMapper;
    @Mock
    private AdminUserApi adminUserApi;

    @Test
    void fill_keepsEveryHistoricalResultAndBatchesOnlyAuthorizedIds() {
        ProjectDeliverySignoffRespVO first = response(100L, "signed");
        ProjectDeliverySignoffRespVO second = response(101L, "voided");
        ProjectOperationLogDO created = log(1L, 100L, "delivery_signoff", "pending", 30L);
        ProjectOperationLogDO confirmed = log(2L, 100L, "delivery_signoff_confirm", "signed", 31L);
        ProjectOperationLogDO cancelled = log(3L, 101L, "delivery_signoff_cancel", "voided", 30L);
        when(operationLogMapper.selectList(any(QueryWrapper.class)))
                .thenReturn(Arrays.asList(created, confirmed, cancelled));
        when(productOutboundMapper.selectBatchIds(Collections.singletonList(20L))).thenReturn(
                Collections.singletonList(ProjectProductOutboundDO.builder()
                        .id(20L).projectId(10L).outboundNo("CK-001").build()));
        Map<Long, AdminUserRespDTO> users = new LinkedHashMap<>();
        users.put(30L, new AdminUserRespDTO().setId(30L).setNickname("登记员工"));
        users.put(31L, new AdminUserRespDTO().setId(31L).setNickname("实际确认员工"));
        when(adminUserApi.getUserMap(Arrays.asList(30L, 31L))).thenReturn(users);
        PageResult<ProjectDeliverySignoffRespVO> page = new PageResult<>(Arrays.asList(first, second), 99L);

        assertSame(page, assembler.fill(page));

        assertEquals(99L, page.getTotal());
        assertEquals("CK-001", first.getOutboundNo());
        assertEquals("CK-001", second.getOutboundNo());
        assertEquals(2, first.getReviewRecords().size());
        assertEquals("pending", first.getReviewRecords().get(0).getStatus());
        assertEquals("signed", first.getReviewRecords().get(1).getStatus());
        assertEquals("实际确认员工", first.getReviewRecords().get(1).getOperatorUserName());
        assertEquals(confirmed.getOperateTime(), first.getReviewRecords().get(1).getOperateTime());
        assertEquals("真实操作意见", first.getReviewRecords().get(1).getReason());
        assertEquals("voided", second.getReviewRecords().get(0).getStatus());
        assertNull(first.getReviewRecordMessage());
        assertEquals("signed", first.getStatus());
        assertEquals("客户签收人", first.getSignoffUser());
        assertEquals(LocalDate.of(2026, 7, 9), first.getSignoffDate());
        assertEquals(20L, first.getOutboundId());
        ArgumentCaptor<QueryWrapper<ProjectOperationLogDO>> query = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(operationLogMapper).selectList(query.capture());
        String sql = query.getValue().getSqlSegment();
        assertTrue(sql.contains("object_code ="));
        assertTrue(sql.contains("biz_id IN"));
        assertTrue(sql.contains("action_type IN"));
        assertTrue(sql.contains("ORDER BY"));
        assertTrue(sql.contains("operate_time ASC"));
        assertTrue(sql.contains("id ASC"));
        assertTrue(sql.indexOf("operate_time ASC") < sql.indexOf("id ASC"));
        assertTrue(query.getValue().getParamNameValuePairs().values().containsAll(Arrays.asList(
                "project_delivery_signoff", 100L, 101L, "delivery_signoff_confirm", "delivery_signoff_cancel",
                "delivery_signoff")));
        verify(productOutboundMapper).selectBatchIds(Collections.singletonList(20L));
        verify(adminUserApi).getUserMap(Arrays.asList(30L, 31L));
        verifyNoMoreInteractions(operationLogMapper, productOutboundMapper, adminUserApi);
    }

    @Test
    void fill_legacySignedLogIsRealConfirmationButPendingLogIsNot() {
        ProjectDeliverySignoffRespVO legacy = response(100L, "signed");
        legacy.setOutboundId(null);
        when(operationLogMapper.selectList(any(QueryWrapper.class)))
                .thenReturn(Collections.singletonList(log(1L, 100L, "delivery_signoff", "signed", 30L)));
        when(adminUserApi.getUserMap(Collections.singletonList(30L))).thenReturn(
                Collections.singletonMap(30L, new AdminUserRespDTO().setNickname("历史操作人")));

        assembler.fill(legacy);

        assertEquals("signed", legacy.getReviewRecords().get(0).getStatus());
        assertEquals("历史操作人", legacy.getReviewRecords().get(0).getOperatorUserName());
        assertNull(legacy.getReviewRecordMessage());
        when(operationLogMapper.selectList(any(QueryWrapper.class)))
                .thenReturn(Collections.singletonList(log(1L, 100L, "delivery_signoff", "pending", 30L)));

        assembler.fill(legacy);

        assertEquals("pending", legacy.getReviewRecords().get(0).getStatus());
        assertNotNull(legacy.getReviewRecordMessage());
    }

    @Test
    void fill_noVisibleLogsDoesNotInventConfirmationFromSignoffFields() {
        ProjectDeliverySignoffRespVO response = response(100L, "signed");
        when(operationLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.emptyList());
        when(productOutboundMapper.selectBatchIds(any())).thenReturn(Collections.emptyList());

        assembler.fill(response);

        assertTrue(response.getReviewRecords().isEmpty());
        assertNotNull(response.getReviewRecordMessage());
        assertNull(response.getOutboundNo());
        verifyNoInteractions(adminUserApi);
    }

    @Test
    void fill_missingLogFieldsRemainMissingAndAreExplicit() {
        ProjectDeliverySignoffRespVO response = response(100L, "signed");
        response.setOutboundId(null);
        ProjectOperationLogDO incomplete = log(1L, 100L, "delivery_signoff_confirm", null, 30L);
        incomplete.setOperateTime(null);
        when(operationLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(incomplete));
        when(adminUserApi.getUserMap(Collections.singletonList(30L))).thenReturn(Collections.emptyMap());

        assembler.fill(response);

        assertNull(response.getReviewRecords().get(0).getStatus());
        assertNull(response.getReviewRecords().get(0).getOperateTime());
        assertNull(response.getReviewRecords().get(0).getOperatorUserName());
        assertNotNull(response.getReviewRecordMessage());
    }

    @Test
    void fill_doesNotAttachOtherObjectDocumentProjectOrAction() {
        ProjectDeliverySignoffRespVO response = response(100L, "signed");
        ProjectOperationLogDO otherObject = log(1L, 100L, "delivery_signoff_confirm", "signed", 30L);
        otherObject.setObjectCode("project");
        ProjectOperationLogDO otherProject = log(2L, 100L, "delivery_signoff_confirm", "signed", 30L);
        otherProject.setProjectId(99L);
        when(operationLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(otherObject,
                otherProject, log(3L, 999L, "delivery_signoff_confirm", "signed", 30L),
                log(4L, 100L, "delivery_signoff_update", "pending", 30L)));
        when(productOutboundMapper.selectBatchIds(any())).thenReturn(Collections.singletonList(
                ProjectProductOutboundDO.builder().id(20L).projectId(99L).outboundNo("其它项目出库").build()));

        assembler.fill(response);

        assertTrue(response.getReviewRecords().isEmpty());
        assertNull(response.getOutboundNo());
        verifyNoInteractions(adminUserApi);
    }

    @Test
    void fill_emptyResponsesDoNotQueryAndQueryFailuresAreNotHidden() {
        assembler.fill(Collections.emptyList());
        assembler.fill(Collections.singletonList(new ProjectDeliverySignoffRespVO()));
        verifyNoInteractions(operationLogMapper, productOutboundMapper, adminUserApi);
        ProjectDeliverySignoffRespVO response = response(100L, "signed");
        response.setOutboundId(null);
        IllegalStateException failure = new IllegalStateException("日志读取失败");
        when(operationLogMapper.selectList(any(QueryWrapper.class))).thenThrow(failure);

        assertSame(failure, assertThrows(IllegalStateException.class, () -> assembler.fill(response)));
    }

    private ProjectDeliverySignoffRespVO response(Long id, String status) {
        ProjectDeliverySignoffRespVO response = new ProjectDeliverySignoffRespVO();
        response.setId(id);
        response.setProjectId(10L);
        response.setOutboundId(20L);
        response.setSignoffUser("客户签收人");
        response.setSignoffDate(LocalDate.of(2026, 7, 9));
        response.setStatus(status);
        return response;
    }

    private ProjectOperationLogDO log(Long id, Long bizId, String action, String status, Long operator) {
        return ProjectOperationLogDO.builder().id(id).objectCode("project_delivery_signoff")
                .bizId(bizId).projectId(10L).actionType(action).actionName("客户签收操作")
                .operatorUserId(operator).operateTime(LocalDateTime.of(2026, 8, 31, 9, id.intValue()))
                .afterSnapshot(status == null ? Collections.emptyMap() : Collections.singletonMap("signoffStatus", status))
                .reason("真实操作意见").build();
    }
}
