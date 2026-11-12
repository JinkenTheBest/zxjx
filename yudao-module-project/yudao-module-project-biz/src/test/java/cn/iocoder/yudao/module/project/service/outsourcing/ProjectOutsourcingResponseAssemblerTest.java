package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingIssueRespVO;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingOrderRespVO;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingReceiptRespVO;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingReconciliationRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderDO;
import cn.iocoder.yudao.module.project.dal.dataobject.operationlog.ProjectOperationLogDO;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingOrderMapper;
import cn.iocoder.yudao.module.project.dal.mysql.operationlog.ProjectOperationLogMapper;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@SuppressWarnings("unchecked")
class ProjectOutsourcingResponseAssemblerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectOutsourcingResponseAssembler assembler;
    @Mock
    private ProjectOutsourcingOrderMapper orderMapper;
    @Mock
    private ProjectPlanApprovalMapper planApprovalMapper;
    @Mock
    private AdminUserApi adminUserApi;
    @Mock
    private ProjectOperationLogMapper operationLogMapper;

    @Test
    void fillOrders_batchesOnlyReferencedIdsAndPreservesPageAndSnapshots() {
        ProjectOutsourcingOrderRespVO first = new ProjectOutsourcingOrderRespVO();
        first.setId(Long.MAX_VALUE);
        first.setPlanApprovalId(21L);
        first.setReleasedBy(31L);
        first.setVendorNameSnapshot("历史供应商");
        first.setStatus("RELEASED");
        ProjectOutsourcingOrderRespVO.Item item = new ProjectOutsourcingOrderRespVO.Item();
        item.setMaterialId(41L);
        item.setMaterialNameSnapshot("历史物料");
        item.setPlannedQuantity(new BigDecimal("12.3400"));
        first.setItems(Collections.singletonList(item));
        ProjectOutsourcingOrderRespVO second = new ProjectOutsourcingOrderRespVO();
        second.setPlanApprovalId(21L);
        second.setReleasedBy(31L);
        List<ProjectOutsourcingOrderRespVO> rows = Arrays.asList(first, second);
        PageResult<ProjectOutsourcingOrderRespVO> page = new PageResult<>(rows, 37L);
        when(planApprovalMapper.selectList(any(SFunction.class), eq(Collections.singleton(21L))))
                .thenReturn(Collections.singletonList(plan()));
        when(adminUserApi.getUserMap(Collections.singleton(31L)))
                .thenReturn(Collections.singletonMap(31L, user(31L, "发布人")));

        assembler.fillOrders(page.getList());

        assertSame(rows, page.getList());
        assertEquals(37L, page.getTotal());
        assertSame(first, rows.get(0));
        assertEquals(Long.MAX_VALUE, first.getId());
        assertEquals(21L, first.getPlanApprovalId());
        assertEquals(31L, first.getReleasedBy());
        assertEquals("PLAN-21", first.getPlanApprovalNo());
        assertEquals("发布人", first.getReleasedByName());
        assertEquals("PLAN-21", second.getPlanApprovalNo());
        assertEquals("发布人", second.getReleasedByName());
        assertEquals("RELEASED", first.getStatus());
        assertEquals("历史供应商", first.getVendorNameSnapshot());
        assertSame(item, first.getItems().get(0));
        assertEquals("历史物料", item.getMaterialNameSnapshot());
        assertEquals(new BigDecimal("12.3400"), item.getPlannedQuantity());
        verify(planApprovalMapper).selectList(any(SFunction.class), eq(Collections.singleton(21L)));
        verify(adminUserApi).getUserMap(Collections.singleton(31L));
        verifyNoMoreInteractions(planApprovalMapper, adminUserApi);
        verifyNoInteractions(orderMapper);
    }

    @Test
    void fillIssues_batchesConfirmationAndReversalNamesWithoutChangingFacts() {
        ProjectOutsourcingIssueRespVO first = new ProjectOutsourcingIssueRespVO();
        first.setOrderId(11L);
        first.setConfirmedBy(31L);
        first.setReversedBy(32L);
        first.setConfirmedAt(LocalDateTime.of(2026, 8, 31, 9, 0));
        first.setReverseReason("原冲销原因");
        ProjectOutsourcingIssueRespVO second = new ProjectOutsourcingIssueRespVO();
        second.setOrderId(11L);
        second.setConfirmedBy(31L);
        when(orderMapper.selectList(any(SFunction.class), eq(Collections.singleton(11L))))
                .thenReturn(Collections.singletonList(order()));
        when(adminUserApi.getUserMap(new HashSet<>(Arrays.asList(31L, 32L)))).thenReturn(reviewers());

        assembler.fillIssues(Arrays.asList(first, second));

        assertEquals("ORDER-11", first.getOrderNo());
        assertEquals("ORDER-11", second.getOrderNo());
        assertEquals("确认人", first.getConfirmedByName());
        assertEquals("冲销人", first.getReversedByName());
        assertNull(second.getReversedByName());
        assertEquals(11L, first.getOrderId());
        assertEquals(31L, first.getConfirmedBy());
        assertEquals(32L, first.getReversedBy());
        assertEquals(LocalDateTime.of(2026, 8, 31, 9, 0), first.getConfirmedAt());
        assertEquals("原冲销原因", first.getReverseReason());
        verify(orderMapper).selectList(any(SFunction.class), eq(Collections.singleton(11L)));
        verify(adminUserApi).getUserMap(new HashSet<>(Arrays.asList(31L, 32L)));
        verifyNoInteractions(planApprovalMapper);
    }

    @Test
    void fillReceipts_usesSameOrderSnapshotForPageAndDetail() {
        ProjectOutsourcingReceiptRespVO pageRow = receipt();
        ProjectOutsourcingReceiptRespVO detail = receipt();
        ProjectOutsourcingReceiptRespVO.Item item = new ProjectOutsourcingReceiptRespVO.Item();
        item.setMaterialNameSnapshot("收货时物料名");
        detail.setItems(Collections.singletonList(item));
        when(orderMapper.selectList(any(SFunction.class), eq(Collections.singleton(11L))))
                .thenReturn(Collections.singletonList(order()));
        when(planApprovalMapper.selectList(any(SFunction.class), eq(Collections.singleton(21L))))
                .thenReturn(Collections.singletonList(plan()));
        when(adminUserApi.getUserMap(new HashSet<>(Arrays.asList(31L, 32L)))).thenReturn(reviewers());

        assembler.fillReceipts(Collections.singletonList(pageRow));
        assembler.fillReceipts(Collections.singletonList(detail));

        for (ProjectOutsourcingReceiptRespVO response : Arrays.asList(pageRow, detail)) {
            assertEquals("ORDER-11", response.getOrderNo());
            assertEquals(11L, response.getOrderId());
            assertEquals(21L, response.getPlanApprovalId());
            assertEquals("PLAN-21", response.getPlanApprovalNo());
            assertEquals(51L, response.getVendorId());
            assertEquals("VENDOR-51", response.getVendorCodeSnapshot());
            assertEquals("历史订单供应商", response.getVendorNameSnapshot());
            assertEquals("PROCESSING", response.getOrderType());
            assertEquals("CNY", response.getCurrency());
            assertEquals("确认人", response.getConfirmedByName());
            assertEquals("冲销人", response.getReversedByName());
        }
        assertNull(pageRow.getItems());
        assertSame(item, detail.getItems().get(0));
        assertEquals("收货时物料名", item.getMaterialNameSnapshot());
    }

    @Test
    void fillReconciliations_includesActualOperationLogUsersInSingleBatch() {
        ProjectOutsourcingReconciliationRespVO response = new ProjectOutsourcingReconciliationRespVO();
        response.setOrderId(11L);
        response.setConfirmedBy(31L);
        response.setReversedBy(32L);
        response.setPayableAmount(new BigDecimal("99.99"));
        ProjectOutsourcingReconciliationRespVO.OperationLog log =
                new ProjectOutsourcingReconciliationRespVO.OperationLog();
        log.setOperatorUserId(33L);
        log.setActionName("confirm");
        response.setOperationLogs(Collections.singletonList(log));
        Map<Long, AdminUserRespDTO> users = reviewers();
        users.put(33L, user(33L, "记录操作人"));
        when(orderMapper.selectList(any(SFunction.class), eq(Collections.singleton(11L))))
                .thenReturn(Collections.singletonList(order()));
        when(adminUserApi.getUserMap(new HashSet<>(Arrays.asList(31L, 32L, 33L)))).thenReturn(users);

        assembler.fillReconciliations(Collections.singletonList(response));

        assertEquals("ORDER-11", response.getOrderNo());
        assertEquals("历史订单供应商", response.getVendorNameSnapshot());
        assertEquals("确认人", response.getConfirmedByName());
        assertEquals("冲销人", response.getReversedByName());
        assertEquals("记录操作人", log.getOperatorUserName());
        assertEquals(33L, log.getOperatorUserId());
        assertEquals("confirm", log.getActionName());
        assertEquals(new BigDecimal("99.99"), response.getPayableAmount());
        verify(adminUserApi).getUserMap(new HashSet<>(Arrays.asList(31L, 32L, 33L)));
    }

    @Test
    void fillMissingReferences_keepsNamesNullInsteadOfInventingFallbacks() {
        ProjectOutsourcingOrderRespVO order = new ProjectOutsourcingOrderRespVO();
        order.setPlanApprovalId(21L);
        order.setReleasedBy(31L);
        ProjectOutsourcingReceiptRespVO receipt = receipt();
        when(planApprovalMapper.selectList(any(SFunction.class), eq(Collections.singleton(21L))))
                .thenReturn(Collections.emptyList());
        when(orderMapper.selectList(any(SFunction.class), eq(Collections.singleton(11L))))
                .thenReturn(Collections.emptyList());
        when(adminUserApi.getUserMap(any())).thenReturn(Collections.emptyMap());

        assembler.fillOrders(Collections.singletonList(order));
        assembler.fillReceipts(Collections.singletonList(receipt));

        assertNull(order.getPlanApprovalNo());
        assertNull(order.getReleasedByName());
        assertNull(receipt.getOrderNo());
        assertNull(receipt.getPlanApprovalNo());
        assertNull(receipt.getConfirmedByName());
        assertNull(receipt.getReversedByName());
        assertEquals(11L, receipt.getOrderId());
    }

    @Test
    void fillEmptyOrIdlessResponses_doesNotQuery() {
        assembler.fillOrders(Collections.emptyList());
        assembler.fillIssues(null);
        assembler.fillReceipts(Collections.emptyList());
        assembler.fillReconciliations(Collections.emptyList());
        assembler.fillOrders(Collections.singletonList(new ProjectOutsourcingOrderRespVO()));
        assembler.fillIssues(Collections.singletonList(new ProjectOutsourcingIssueRespVO()));
        assembler.fillReceipts(Collections.singletonList(new ProjectOutsourcingReceiptRespVO()));
        assembler.fillReconciliations(Collections.singletonList(new ProjectOutsourcingReconciliationRespVO()));

        verifyNoInteractions(orderMapper, planApprovalMapper, adminUserApi, operationLogMapper);
    }

    @Test
    void fillIssues_queriesExactConfirmationLogsForDistinctAuthorizedIds() {
        ProjectOutsourcingIssueRespVO first = new ProjectOutsourcingIssueRespVO();
        first.setId(101L);
        first.setProjectId(201L);
        first.setReverseReason("冲销意见不能冒充确认意见");
        ProjectOutsourcingIssueRespVO duplicate = new ProjectOutsourcingIssueRespVO();
        duplicate.setId(101L);
        duplicate.setProjectId(201L);
        ProjectOutsourcingIssueRespVO missing = new ProjectOutsourcingIssueRespVO();
        missing.setId(102L);
        missing.setProjectId(201L);
        when(operationLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                confirmationLog(11L, "project_outsourcing_issue", 101L, "outsourcing_issue_reverse", "不能混入"),
                confirmationLog(10L, "project_outsourcing_receipt", 101L, "outsourcing_issue_confirm", "错误对象"),
                confirmationLog(9L, "project_outsourcing_issue", 101L, "outsourcing_issue_confirm", "真实确认意见"),
                confirmationLog(8L, "project_outsourcing_issue", 101L, "outsourcing_issue_confirm", "更早意见"),
                confirmationLog(7L, "project_outsourcing_issue", 999L, "outsourcing_issue_confirm", "其它单据")));

        assembler.fillIssues(Arrays.asList(first, duplicate, missing));

        assertEquals("真实确认意见", first.getConfirmReason());
        assertEquals("真实确认意见", duplicate.getConfirmReason());
        assertNull(missing.getConfirmReason());
        assertEquals("冲销意见不能冒充确认意见", first.getReverseReason());
        ArgumentCaptor<QueryWrapper<ProjectOperationLogDO>> query = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(operationLogMapper).selectList(query.capture());
        String sql = query.getValue().getSqlSegment();
        assertTrue(sql.contains("object_code ="));
        assertTrue(sql.contains("biz_id IN"));
        assertTrue(sql.contains("action_type ="));
        assertTrue(sql.contains("ORDER BY operate_time DESC,id DESC"));
        assertEquals(new HashSet<>(Arrays.asList("project_outsourcing_issue", "outsourcing_issue_confirm", 101L, 102L)),
                new HashSet<>(query.getValue().getParamNameValuePairs().values()));
        assertEquals(4, query.getValue().getParamNameValuePairs().size());
        verifyNoMoreInteractions(operationLogMapper);
        verifyNoInteractions(orderMapper, planApprovalMapper, adminUserApi);
    }

    @Test
    void fillReceipts_keepsConfirmationReasonSeparateAndRejectsWrongProjectLog() {
        ProjectOutsourcingReceiptRespVO first = new ProjectOutsourcingReceiptRespVO();
        first.setId(101L);
        first.setProjectId(201L);
        first.setReverseReason("收货冲销意见");
        ProjectOutsourcingReceiptRespVO wrongProject = new ProjectOutsourcingReceiptRespVO();
        wrongProject.setId(102L);
        wrongProject.setProjectId(202L);
        when(operationLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                confirmationLog(9L, "project_outsourcing_receipt", 101L, "outsourcing_receipt_confirm", "收货确认意见"),
                confirmationLog(8L, "project_outsourcing_receipt", 102L, "outsourcing_receipt_confirm", "其它项目意见")));

        assembler.fillReceipts(Arrays.asList(first, wrongProject));

        assertEquals("收货确认意见", first.getConfirmReason());
        assertEquals("收货冲销意见", first.getReverseReason());
        assertNull(wrongProject.getConfirmReason());
        ArgumentCaptor<QueryWrapper<ProjectOperationLogDO>> query = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(operationLogMapper).selectList(query.capture());
        query.getValue().getSqlSegment();
        assertEquals(new HashSet<>(Arrays.asList("project_outsourcing_receipt", "outsourcing_receipt_confirm", 101L, 102L)),
                new HashSet<>(query.getValue().getParamNameValuePairs().values()));
    }

    @Test
    void fillIssues_propagatesConfirmationLogLookupFailure() {
        ProjectOutsourcingIssueRespVO response = new ProjectOutsourcingIssueRespVO();
        response.setId(101L);
        IllegalStateException failure = new IllegalStateException("日志查询失败");
        when(operationLogMapper.selectList(any(QueryWrapper.class))).thenThrow(failure);

        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> assembler.fillIssues(Collections.singletonList(response))));
    }

    @Test
    void fillReconciliations_translatesKnownLogActionWithoutMutatingStoredLog() {
        ProjectOperationLogDO stored = confirmationLog(9L, "project_outsourcing_reconciliation", 101L,
                "outsourcing_reconciliation_confirm", "原意见");
        stored.setActionName("Confirm outsourcing reconciliation");
        ProjectOutsourcingReconciliationRespVO response = new ProjectOutsourcingReconciliationRespVO();
        response.setOperationLogs(BeanUtils.toBean(Collections.singletonList(stored),
                ProjectOutsourcingReconciliationRespVO.OperationLog.class));

        assembler.fillReconciliations(Collections.singletonList(response));

        assertEquals("确认外协对账单", response.getOperationLogs().get(0).getActionName());
        assertEquals("outsourcing_reconciliation_confirm", response.getOperationLogs().get(0).getActionType());
        assertEquals("原意见", response.getOperationLogs().get(0).getReason());
        assertEquals("Confirm outsourcing reconciliation", stored.getActionName());
        verifyNoInteractions(operationLogMapper);
    }

    @Test
    void fillOrders_propagatesLookupFailure() {
        ProjectOutsourcingOrderRespVO response = new ProjectOutsourcingOrderRespVO();
        response.setReleasedBy(31L);
        IllegalStateException failure = new IllegalStateException("用户查询失败");
        when(adminUserApi.getUserMap(Collections.singleton(31L))).thenThrow(failure);

        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> assembler.fillOrders(Collections.singletonList(response))));
    }

    private static ProjectOutsourcingReceiptRespVO receipt() {
        ProjectOutsourcingReceiptRespVO response = new ProjectOutsourcingReceiptRespVO();
        response.setOrderId(11L);
        response.setConfirmedBy(31L);
        response.setReversedBy(32L);
        return response;
    }

    private static ProjectOperationLogDO confirmationLog(Long id, String objectCode, Long bizId,
            String actionType, String reason) {
        return ProjectOperationLogDO.builder().id(id).objectCode(objectCode).bizId(bizId).projectId(201L)
                .actionType(actionType).reason(reason).build();
    }

    private static ProjectOutsourcingOrderDO order() {
        return ProjectOutsourcingOrderDO.builder().id(11L).orderNo("ORDER-11").planApprovalId(21L)
                .vendorId(51L).vendorCodeSnapshot("VENDOR-51").vendorNameSnapshot("历史订单供应商")
                .orderType("PROCESSING").currency("CNY").build();
    }

    private static ProjectPlanApprovalDO plan() {
        return ProjectPlanApprovalDO.builder().id(21L).planNo("PLAN-21").build();
    }

    private static Map<Long, AdminUserRespDTO> reviewers() {
        Map<Long, AdminUserRespDTO> result = new HashMap<>();
        result.put(31L, user(31L, "确认人"));
        result.put(32L, user(32L, "冲销人"));
        return result;
    }

    private static AdminUserRespDTO user(Long id, String nickname) {
        AdminUserRespDTO user = new AdminUserRespDTO();
        user.setId(id);
        user.setNickname(nickname);
        return user;
    }
}
