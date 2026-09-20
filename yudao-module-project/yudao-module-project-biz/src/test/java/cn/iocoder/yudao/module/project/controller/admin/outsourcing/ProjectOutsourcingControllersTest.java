package cn.iocoder.yudao.module.project.controller.admin.outsourcing;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingActionReqVO;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingConsumptionReqVO;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingIssueCreateReqVO;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingIssueItemReqVO;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingIssuePageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingIssueRespVO;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingIssueUpdateReqVO;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingOrderItemReqVO;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingOrderPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingOrderRespVO;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingOrderSaveReqVO;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingReceiptCreateReqVO;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingReceiptItemReqVO;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingReceiptPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingReceiptRespVO;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingReceiptUpdateReqVO;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingReconciliationCreateReqVO;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingReconciliationLossReqVO;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingReconciliationPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingReconciliationRespVO;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingReconciliationUpdateReqVO;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingVendorPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingVendorRespVO;
import cn.iocoder.yudao.module.project.controller.admin.outsourcing.vo.ProjectOutsourcingVendorSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingIssueDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingIssueItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationCancelSnapshotDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationChargeDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationLossDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingVendorDO;
import cn.iocoder.yudao.module.project.dal.dataobject.operationlog.ProjectOperationLogDO;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingOrderMapper;
import cn.iocoder.yudao.module.project.dal.mysql.operationlog.ProjectOperationLogMapper;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingResponseAssembler;
import cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingIssueService;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingOrderService;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingReceiptService;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingReconciliationService;
import cn.iocoder.yudao.module.project.service.outsourcing.ProjectOutsourcingVendorService;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingActionDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingIssueCreateDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingIssueDetailDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingIssuePageDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingIssueUpdateDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingOrderPageDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingOrderSaveDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReceiptCreateDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReceiptPageDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReceiptUpdateDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReconciliationCreateDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReconciliationDetailDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReconciliationPageDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReconciliationUpdateDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingVendorSaveDTO;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import javax.validation.ConstraintViolation;
import javax.validation.Validation;
import javax.validation.Validator;
import javax.validation.constraints.Positive;
import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectOutsourcingControllersTest extends BaseMockitoUnitTest {

    private static final Long LOGIN_USER_ID = 30L;
    private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();

    @InjectMocks
    private ProjectOutsourcingVendorController vendorController;
    @InjectMocks
    private ProjectOutsourcingOrderController orderController;
    @InjectMocks
    private ProjectOutsourcingIssueController issueController;
    @InjectMocks
    private ProjectOutsourcingReceiptController receiptController;
    @InjectMocks
    private ProjectOutsourcingReconciliationController reconciliationController;

    @Mock
    private ProjectOutsourcingVendorService vendorService;
    @Mock
    private ProjectOutsourcingOrderService orderService;
    @Mock
    private ProjectOutsourcingIssueService issueService;
    @Mock
    private ProjectOutsourcingReceiptService receiptService;
    @Mock
    private ProjectOutsourcingReconciliationService reconciliationService;
    @Mock
    private ProjectBaseMapper projectBaseMapper;
    @Mock
    private ProjectOutsourcingOrderMapper orderMapper;
    @Mock
    private ProjectPlanApprovalMapper planApprovalMapper;
    @Mock
    private AdminUserApi adminUserApi;
    @Mock
    private ProjectOperationLogMapper operationLogMapper;

    @BeforeEach
    void setUpAssemblers() {
        ProjectResponseNameAssembler projectNameAssembler = new ProjectResponseNameAssembler();
        ReflectionTestUtils.setField(projectNameAssembler, "projectBaseMapper", projectBaseMapper);
        ProjectOutsourcingResponseAssembler responseAssembler = new ProjectOutsourcingResponseAssembler();
        ReflectionTestUtils.setField(responseAssembler, "orderMapper", orderMapper);
        ReflectionTestUtils.setField(responseAssembler, "planApprovalMapper", planApprovalMapper);
        ReflectionTestUtils.setField(responseAssembler, "adminUserApi", adminUserApi);
        ReflectionTestUtils.setField(responseAssembler, "operationLogMapper", operationLogMapper);
        for (Object controller : Arrays.asList(orderController, issueController, receiptController,
                reconciliationController)) {
            ReflectionTestUtils.setField(controller, "projectNameAssembler", projectNameAssembler);
            ReflectionTestUtils.setField(controller, "responseAssembler", responseAssembler);
        }
    }

    @Test
    void testVendorWritesMapDtoAndUseLoginUser() {
        ProjectOutsourcingVendorSaveReqVO request = vendorRequest();
        ProjectOutsourcingActionReqVO action = actionRequest();
        when(vendorService.createVendor(org.mockito.ArgumentMatchers.any(), eq(LOGIN_USER_ID))).thenReturn(11L);

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(LOGIN_USER_ID);
            assertEquals(11L, vendorController.createVendor(request).getData());
            assertTrue(vendorController.updateVendor(request).getData());
            assertTrue(vendorController.disableVendor(11L, action).getData());
            assertTrue(vendorController.deleteVendor(11L, action).getData());
        }

        ArgumentCaptor<ProjectOutsourcingVendorSaveDTO> createCaptor =
                ArgumentCaptor.forClass(ProjectOutsourcingVendorSaveDTO.class);
        ArgumentCaptor<ProjectOutsourcingVendorSaveDTO> updateCaptor =
                ArgumentCaptor.forClass(ProjectOutsourcingVendorSaveDTO.class);
        ArgumentCaptor<ProjectOutsourcingActionDTO> actionCaptor =
                ArgumentCaptor.forClass(ProjectOutsourcingActionDTO.class);
        verify(vendorService).createVendor(createCaptor.capture(), eq(LOGIN_USER_ID));
        verify(vendorService).updateVendor(updateCaptor.capture(), eq(LOGIN_USER_ID));
        verify(vendorService).disableVendor(eq(11L), actionCaptor.capture(), eq(LOGIN_USER_ID));
        verify(vendorService).deleteVendor(eq(11L), actionCaptor.capture(), eq(LOGIN_USER_ID));
        assertVendorSaveDTO(createCaptor.getValue());
        assertVendorSaveDTO(updateCaptor.getValue());
        actionCaptor.getAllValues().forEach(this::assertActionDTO);
    }

    @Test
    void testOrderWritesMapNestedDtoAndUseLoginUser() {
        ProjectOutsourcingOrderSaveReqVO request = orderRequest();
        ProjectOutsourcingActionReqVO action = actionRequest();
        when(orderService.createOrder(org.mockito.ArgumentMatchers.any(), eq(LOGIN_USER_ID))).thenReturn(21L);

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(LOGIN_USER_ID);
            assertEquals(21L, orderController.createOrder(request).getData());
            assertTrue(orderController.updateOrder(request).getData());
            assertTrue(orderController.deleteOrder(21L, action).getData());
            assertTrue(orderController.releaseOrder(21L, action).getData());
            assertTrue(orderController.cancelOrder(21L, action).getData());
        }

        ArgumentCaptor<ProjectOutsourcingOrderSaveDTO> createCaptor =
                ArgumentCaptor.forClass(ProjectOutsourcingOrderSaveDTO.class);
        ArgumentCaptor<ProjectOutsourcingOrderSaveDTO> updateCaptor =
                ArgumentCaptor.forClass(ProjectOutsourcingOrderSaveDTO.class);
        ArgumentCaptor<ProjectOutsourcingActionDTO> actionCaptor =
                ArgumentCaptor.forClass(ProjectOutsourcingActionDTO.class);
        verify(orderService).createOrder(createCaptor.capture(), eq(LOGIN_USER_ID));
        verify(orderService).updateOrder(updateCaptor.capture(), eq(LOGIN_USER_ID));
        verify(orderService).deleteOrder(eq(21L), actionCaptor.capture(), eq(LOGIN_USER_ID));
        verify(orderService).releaseOrder(eq(21L), actionCaptor.capture(), eq(LOGIN_USER_ID));
        verify(orderService).cancelOrder(eq(21L), actionCaptor.capture(), eq(LOGIN_USER_ID));
        assertOrderSaveDTO(createCaptor.getValue());
        assertOrderSaveDTO(updateCaptor.getValue());
        actionCaptor.getAllValues().forEach(this::assertActionDTO);
    }

    @Test
    void testIssueWritesMapNestedDtoAndUseLoginUser() {
        ProjectOutsourcingIssueCreateReqVO createRequest = issueCreateRequest();
        ProjectOutsourcingIssueUpdateReqVO updateRequest = issueUpdateRequest();
        ProjectOutsourcingActionReqVO action = actionRequest();
        when(issueService.createIssue(org.mockito.ArgumentMatchers.any(), eq(LOGIN_USER_ID))).thenReturn(41L);

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(LOGIN_USER_ID);
            assertEquals(41L, issueController.createIssue(createRequest).getData());
            assertTrue(issueController.updateIssue(updateRequest).getData());
            assertTrue(issueController.deleteIssue(41L, action).getData());
            assertTrue(issueController.confirmIssue(41L, action).getData());
            assertTrue(issueController.reverseIssue(41L, action).getData());
        }

        ArgumentCaptor<ProjectOutsourcingIssueCreateDTO> createCaptor =
                ArgumentCaptor.forClass(ProjectOutsourcingIssueCreateDTO.class);
        ArgumentCaptor<ProjectOutsourcingIssueUpdateDTO> updateCaptor =
                ArgumentCaptor.forClass(ProjectOutsourcingIssueUpdateDTO.class);
        ArgumentCaptor<ProjectOutsourcingActionDTO> actionCaptor =
                ArgumentCaptor.forClass(ProjectOutsourcingActionDTO.class);
        verify(issueService).createIssue(createCaptor.capture(), eq(LOGIN_USER_ID));
        verify(issueService).updateIssue(updateCaptor.capture(), eq(LOGIN_USER_ID));
        verify(issueService).deleteIssue(eq(41L), actionCaptor.capture(), eq(LOGIN_USER_ID));
        verify(issueService).confirmIssue(eq(41L), actionCaptor.capture(), eq(LOGIN_USER_ID));
        verify(issueService).reverseIssue(eq(41L), actionCaptor.capture(), eq(LOGIN_USER_ID));
        assertIssueCreateDTO(createCaptor.getValue());
        assertIssueUpdateDTO(updateCaptor.getValue());
        actionCaptor.getAllValues().forEach(this::assertActionDTO);
    }

    @Test
    void testReceiptWritesMapConsumptionDtoAndUseLoginUser() {
        ProjectOutsourcingReceiptCreateReqVO createRequest = receiptCreateRequest();
        ProjectOutsourcingReceiptUpdateReqVO updateRequest = receiptUpdateRequest();
        ProjectOutsourcingActionReqVO action = actionRequest();
        when(receiptService.createReceipt(org.mockito.ArgumentMatchers.any(), eq(LOGIN_USER_ID))).thenReturn(61L);

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(LOGIN_USER_ID);
            assertEquals(61L, receiptController.createReceipt(createRequest).getData());
            assertTrue(receiptController.updateReceipt(updateRequest).getData());
            assertTrue(receiptController.deleteReceipt(61L, action).getData());
            assertTrue(receiptController.confirmReceipt(61L, action).getData());
            assertTrue(receiptController.reverseReceipt(61L, action).getData());
        }

        ArgumentCaptor<ProjectOutsourcingReceiptCreateDTO> createCaptor =
                ArgumentCaptor.forClass(ProjectOutsourcingReceiptCreateDTO.class);
        ArgumentCaptor<ProjectOutsourcingReceiptUpdateDTO> updateCaptor =
                ArgumentCaptor.forClass(ProjectOutsourcingReceiptUpdateDTO.class);
        ArgumentCaptor<ProjectOutsourcingActionDTO> actionCaptor =
                ArgumentCaptor.forClass(ProjectOutsourcingActionDTO.class);
        verify(receiptService).createReceipt(createCaptor.capture(), eq(LOGIN_USER_ID));
        verify(receiptService).updateReceipt(updateCaptor.capture(), eq(LOGIN_USER_ID));
        verify(receiptService).deleteReceipt(eq(61L), actionCaptor.capture(), eq(LOGIN_USER_ID));
        verify(receiptService).confirmReceipt(eq(61L), actionCaptor.capture(), eq(LOGIN_USER_ID));
        verify(receiptService).reverseReceipt(eq(61L), actionCaptor.capture(), eq(LOGIN_USER_ID));
        assertReceiptCreateDTO(createCaptor.getValue());
        assertReceiptUpdateDTO(updateCaptor.getValue());
        actionCaptor.getAllValues().forEach(this::assertActionDTO);
    }

    @Test
    void testReconciliationWritesMapLossesAndUseLoginUser() {
        ProjectOutsourcingReconciliationCreateReqVO createRequest = reconciliationCreateRequest();
        ProjectOutsourcingReconciliationUpdateReqVO updateRequest = reconciliationUpdateRequest();
        ProjectOutsourcingActionReqVO action = actionRequest();
        when(reconciliationService.createReconciliation(org.mockito.ArgumentMatchers.any(), eq(LOGIN_USER_ID)))
                .thenReturn(91L);

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(LOGIN_USER_ID);
            assertEquals(91L, reconciliationController.createReconciliation(createRequest).getData());
            assertTrue(reconciliationController.updateReconciliation(updateRequest).getData());
            assertTrue(reconciliationController.deleteReconciliation(91L, action).getData());
            assertTrue(reconciliationController.confirmReconciliation(91L, action).getData());
            assertTrue(reconciliationController.reverseReconciliation(91L, action).getData());
        }

        ArgumentCaptor<ProjectOutsourcingReconciliationCreateDTO> createCaptor =
                ArgumentCaptor.forClass(ProjectOutsourcingReconciliationCreateDTO.class);
        ArgumentCaptor<ProjectOutsourcingReconciliationUpdateDTO> updateCaptor =
                ArgumentCaptor.forClass(ProjectOutsourcingReconciliationUpdateDTO.class);
        ArgumentCaptor<ProjectOutsourcingActionDTO> actionCaptor =
                ArgumentCaptor.forClass(ProjectOutsourcingActionDTO.class);
        verify(reconciliationService).createReconciliation(createCaptor.capture(), eq(LOGIN_USER_ID));
        verify(reconciliationService).updateReconciliation(updateCaptor.capture(), eq(LOGIN_USER_ID));
        verify(reconciliationService).deleteReconciliation(eq(91L), actionCaptor.capture(), eq(LOGIN_USER_ID));
        verify(reconciliationService).confirmReconciliation(eq(91L), actionCaptor.capture(), eq(LOGIN_USER_ID));
        verify(reconciliationService).reverseReconciliation(eq(91L), actionCaptor.capture(), eq(LOGIN_USER_ID));
        assertReconciliationCreateDTO(createCaptor.getValue());
        assertReconciliationUpdateDTO(updateCaptor.getValue());
        actionCaptor.getAllValues().forEach(this::assertActionDTO);
    }

    @Test
    @SuppressWarnings("unchecked")
    void testReconciliationDetailPageAndInvisibleResult() {
        when(projectBaseMapper.selectNamesByAuthorizedIds(Collections.singletonList(1L)))
                .thenReturn(Collections.singletonList(ProjectBaseDO.builder().id(1L).projectName("外协项目").build()));
        when(orderMapper.selectList(any(SFunction.class), eq(Collections.singleton(21L))))
                .thenReturn(Collections.singletonList(ProjectOutsourcingOrderDO.builder()
                        .id(21L).orderNo("O-001").build()));
        ProjectOutsourcingReconciliationDO reconciliation = ProjectOutsourcingReconciliationDO.builder()
                .id(91L).reconciliationNo("RC-001").orderId(21L).projectId(1L).status("confirmed")
                .serviceGrossAmount(new BigDecimal("100.00")).payableAmount(new BigDecimal("95.00")).build();
        when(reconciliationService.getReconciliationDetail(91L)).thenReturn(
                ProjectOutsourcingReconciliationDetailDTO.builder()
                        .reconciliation(reconciliation).orderType("PROCESSING")
                        .charges(Collections.singletonList(ProjectOutsourcingReconciliationChargeDO.builder()
                                .id(92L).reconciliationId(91L).chargeType("service")
                                .grossAmount(new BigDecimal("100.00")).build()))
                        .losses(Collections.singletonList(ProjectOutsourcingReconciliationLossDO.builder()
                                .id(93L).reconciliationId(91L).orderItemId(22L)
                                .quantity(new BigDecimal("1.0000")).amount(new BigDecimal("5.00")).build()))
                        .cancelSnapshots(Collections.singletonList(
                                ProjectOutsourcingReconciliationCancelSnapshotDO.builder()
                                        .id(94L).reconciliationId(91L).orderItemId(22L)
                                        .cancelledQuantityDelta(new BigDecimal("1.0000")).build()))
                        .inputQuantityFacts(Collections.emptyList()).lossAllocations(Collections.emptyList())
                        .stockLedgers(Collections.emptyList()).costLedgers(Collections.emptyList())
                        .operationLogs(Collections.emptyList()).build());
        when(reconciliationService.getReconciliationPage(org.mockito.ArgumentMatchers.any()))
                .thenReturn(new PageResult<>(Collections.singletonList(
                        ProjectOutsourcingReconciliationDO.builder().id(91L).orderId(21L).projectId(1L).build()), 1L));
        ProjectOutsourcingReconciliationPageReqVO pageRequest = new ProjectOutsourcingReconciliationPageReqVO();
        pageRequest.setPageNo(2);
        pageRequest.setPageSize(50);
        pageRequest.setReconciliationNo("RC-001");
        pageRequest.setOrderId(21L);
        pageRequest.setProjectId(1L);
        pageRequest.setStatus("confirmed");

        ProjectOutsourcingReconciliationRespVO detail =
                reconciliationController.getReconciliation(91L).getData();
        CommonResult<PageResult<ProjectOutsourcingReconciliationRespVO>> page =
                reconciliationController.getReconciliationPage(pageRequest);

        assertEquals("RC-001", detail.getReconciliationNo());
        assertEquals(21L, detail.getOrderId());
        assertEquals("O-001", detail.getOrderNo());
        assertEquals("外协项目", detail.getProjectName());
        assertEquals("O-001", page.getData().getList().get(0).getOrderNo());
        assertEquals("外协项目", page.getData().getList().get(0).getProjectName());
        assertEquals(92L, detail.getCharges().get(0).getId());
        assertEquals(93L, detail.getLosses().get(0).getId());
        assertEquals(94L, detail.getCancelSnapshots().get(0).getId());
        assertEquals(1L, page.getData().getTotal());
        ArgumentCaptor<ProjectOutsourcingReconciliationPageDTO> pageCaptor =
                ArgumentCaptor.forClass(ProjectOutsourcingReconciliationPageDTO.class);
        verify(reconciliationService).getReconciliationPage(pageCaptor.capture());
        assertReconciliationPageDTO(pageCaptor.getValue());

        assertNull(reconciliationController.getReconciliation(404L).getData());
        verify(reconciliationService).getReconciliationDetail(404L);
    }

    @Test
    @SuppressWarnings("unchecked")
    void testDetailsAndPagesMapHeadersAndItems() {
        when(operationLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                ProjectOperationLogDO.builder().id(901L).objectCode("project_outsourcing_issue")
                        .bizId(41L).projectId(1L).actionType("outsourcing_issue_confirm")
                        .reason("发料核对无误").build(),
                ProjectOperationLogDO.builder().id(902L).objectCode("project_outsourcing_receipt")
                        .bizId(61L).projectId(1L).actionType("outsourcing_receipt_confirm")
                        .reason("收货数量已核实").build()));
        when(projectBaseMapper.selectNamesByAuthorizedIds(Collections.singletonList(1L)))
                .thenReturn(Collections.singletonList(ProjectBaseDO.builder().id(1L).projectName("外协项目").build()));
        when(orderMapper.selectList(any(SFunction.class), eq(Collections.singleton(21L))))
                .thenReturn(Collections.singletonList(ProjectOutsourcingOrderDO.builder()
                        .id(21L).orderNo("O-001").planApprovalId(2L).vendorId(11L)
                        .vendorCodeSnapshot("V-001").vendorNameSnapshot("Vendor A")
                        .orderType("repair").currency("CNY").build()));
        when(planApprovalMapper.selectList(any(SFunction.class), eq(Collections.singleton(2L))))
                .thenReturn(Collections.singletonList(ProjectPlanApprovalDO.builder().id(2L).planNo("PLAN-001").build()));
        AdminUserRespDTO user = new AdminUserRespDTO();
        user.setId(30L);
        user.setNickname("外协审核员");
        when(adminUserApi.getUserMap(Collections.singleton(30L))).thenReturn(Collections.singletonMap(30L, user));
        when(vendorService.getVendor(11L)).thenReturn(ProjectOutsourcingVendorDO.builder()
                .id(11L).vendorCode("V-001").vendorName("Vendor A").build());
        when(vendorService.getVendorPage(org.mockito.ArgumentMatchers.any())).thenReturn(new PageResult<>(
                Collections.singletonList(ProjectOutsourcingVendorDO.builder().id(11L).build()), 1L));
        when(orderService.getOrder(21L)).thenReturn(ProjectOutsourcingOrderDO.builder().id(21L)
                .orderNo("O-001").projectId(1L).planApprovalId(2L).vendorId(11L)
                .vendorCodeSnapshot("V-001").vendorNameSnapshot("Vendor A").orderType("repair")
                .currency("CNY").plannedStartDate(LocalDate.of(2026, 7, 1))
                .plannedEndDate(LocalDate.of(2026, 7, 31)).status("released").releasedBy(30L)
                .releasedAt(LocalDateTime.of(2026, 7, 2, 9, 0)).remark("order remark").build());
        when(orderService.getOrderItems(21L)).thenReturn(Collections.singletonList(
                ProjectOutsourcingOrderItemDO.builder().id(22L).orderId(21L).itemRole("output")
                        .returnOfItemId(20L).materialId(31L).materialCodeSnapshot("M-001")
                        .materialNameSnapshot("Material A").specModelSnapshot("S1").unitSnapshot("kg")
                        .plannedQuantity(new BigDecimal("2.0000")).cancelledQuantity(BigDecimal.ZERO)
                        .settlementBasis("repaired_return").settlementQuantity(new BigDecimal("2.0000"))
                        .taxIncludedUnitPrice(new BigDecimal("10.00")).taxRate(new BigDecimal("13.0000"))
                        .remark("item remark").build()));
        ProjectOutsourcingIssueDetailDTO issueDetail = ProjectOutsourcingIssueDetailDTO.builder()
                .issue(ProjectOutsourcingIssueDO.builder().id(41L).issueNo("I-001")
                        .orderId(21L).projectId(1L).confirmedBy(30L).status("confirmed").build())
                .items(Collections.singletonList(ProjectOutsourcingIssueDetailDTO.Item.builder()
                        .item(ProjectOutsourcingIssueItemDO.builder().id(42L)
                                .sourceStockLedgerId(901L).targetStockLedgerId(902L).build())
                        .plannedQuantity(new BigDecimal("2.0000"))
                        .cancelledQuantity(BigDecimal.ZERO)
                        .confirmedNetQuantity(new BigDecimal("2.0000"))
                        .remainingIssueQuantity(BigDecimal.ZERO).build()))
                .build();
        when(issueService.getIssueDetail(41L)).thenReturn(issueDetail);
        when(receiptService.getReceipt(61L)).thenReturn(ProjectOutsourcingReceiptDO.builder().id(61L)
                .receiptNo("R-001").orderId(21L).projectId(1L).status("confirmed")
                .requestId("receipt-request").confirmedBy(30L)
                .confirmedAt(LocalDateTime.of(2026, 7, 4, 9, 0)).remark("receipt remark").build());
        when(receiptService.getReceiptItems(61L)).thenReturn(Collections.singletonList(
                ProjectOutsourcingReceiptItemDO.builder().id(62L).receiptId(61L).orderItemId(71L)
                        .itemType("output").materialId(31L).materialCodeSnapshot("M-001")
                        .materialNameSnapshot("Material A").specModelSnapshot("S1").unitSnapshot("kg")
                        .quantity(new BigDecimal("1.0000")).sourceWarehouseCode("OUTSOURCE:21")
                        .sourceWarehouseName("Outsourcing 21").targetWarehouseCode("WH-B")
                        .targetWarehouseName("Warehouse B").sourceStockLedgerId(903L)
                        .targetStockLedgerId(904L).build()));

        CommonResult<ProjectOutsourcingVendorRespVO> vendor = vendorController.getVendor(11L);
        CommonResult<ProjectOutsourcingOrderRespVO> order = orderController.getOrder(21L);
        CommonResult<ProjectOutsourcingIssueRespVO> issue = issueController.getIssue(41L);
        CommonResult<ProjectOutsourcingReceiptRespVO> receipt = receiptController.getReceipt(61L);
        CommonResult<PageResult<ProjectOutsourcingVendorRespVO>> page =
                vendorController.getVendorPage(new ProjectOutsourcingVendorPageReqVO());

        assertEquals("Vendor A", vendor.getData().getVendorName());
        assertEquals("O-001", order.getData().getOrderNo());
        assertEquals("外协项目", order.getData().getProjectName());
        assertEquals(2L, order.getData().getPlanApprovalId());
        assertEquals("PLAN-001", order.getData().getPlanApprovalNo());
        assertEquals("外协审核员", order.getData().getReleasedByName());
        assertEquals("V-001", order.getData().getVendorCodeSnapshot());
        assertEquals("output", order.getData().getItems().get(0).getItemRole());
        assertEquals(22L, order.getData().getItems().get(0).getId());
        assertEquals("I-001", issue.getData().getIssueNo());
        assertEquals("外协项目", issue.getData().getProjectName());
        assertEquals(21L, issue.getData().getOrderId());
        assertEquals("O-001", issue.getData().getOrderNo());
        assertEquals("外协审核员", issue.getData().getConfirmedByName());
        assertEquals("发料核对无误", issue.getData().getConfirmReason());
        assertEquals("confirmed", issue.getData().getStatus());
        assertEquals(42L, issue.getData().getItems().get(0).getId());
        assertEquals(901L, issue.getData().getItems().get(0).getSourceStockLedgerId());
        assertEquals(902L, issue.getData().getItems().get(0).getTargetStockLedgerId());
        assertEquals("R-001", receipt.getData().getReceiptNo());
        assertEquals("外协项目", receipt.getData().getProjectName());
        assertEquals(21L, receipt.getData().getOrderId());
        assertEquals("O-001", receipt.getData().getOrderNo());
        assertEquals("PLAN-001", receipt.getData().getPlanApprovalNo());
        assertEquals("Vendor A", receipt.getData().getVendorNameSnapshot());
        assertEquals("Material A", receipt.getData().getItems().get(0).getMaterialNameSnapshot());
        assertEquals("外协审核员", receipt.getData().getConfirmedByName());
        assertEquals("收货数量已核实", receipt.getData().getConfirmReason());
        assertEquals("confirmed", receipt.getData().getStatus());
        assertEquals(62L, receipt.getData().getItems().get(0).getId());
        assertEquals(903L, receipt.getData().getItems().get(0).getSourceStockLedgerId());
        assertEquals(904L, receipt.getData().getItems().get(0).getTargetStockLedgerId());
        assertEquals(1L, page.getData().getTotal());
    }

    @Test
    @SuppressWarnings("unchecked")
    void testIssueAndReceiptPagesWithoutConfirmationLogsKeepReasonMissing() {
        when(operationLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.emptyList());
        when(issueService.getIssuePage(any())).thenReturn(new PageResult<>(Collections.singletonList(
                ProjectOutsourcingIssueDO.builder().id(41L).projectId(1L).status("reversed")
                        .reverseReason("发料冲销原因").build()), 1L));
        when(receiptService.getReceiptPage(any())).thenReturn(new PageResult<>(Collections.singletonList(
                ProjectOutsourcingReceiptDO.builder().id(61L).projectId(1L).status("reversed")
                        .reverseReason("收货冲销原因").build()), 1L));

        PageResult<ProjectOutsourcingIssueRespVO> issues =
                issueController.getIssuePage(new ProjectOutsourcingIssuePageReqVO()).getData();
        PageResult<ProjectOutsourcingReceiptRespVO> receipts =
                receiptController.getReceiptPage(new ProjectOutsourcingReceiptPageReqVO()).getData();

        assertEquals(1L, issues.getTotal());
        assertEquals(1L, receipts.getTotal());
        assertEquals(41L, issues.getList().get(0).getId());
        assertEquals(61L, receipts.getList().get(0).getId());
        assertNull(issues.getList().get(0).getConfirmReason());
        assertNull(receipts.getList().get(0).getConfirmReason());
        assertEquals("发料冲销原因", issues.getList().get(0).getReverseReason());
        assertEquals("收货冲销原因", receipts.getList().get(0).getReverseReason());
    }

    @Test
    void testOrderIssueAndReceiptPagesMapAllFilters() {
        ProjectOutsourcingOrderPageReqVO orderRequest = new ProjectOutsourcingOrderPageReqVO();
        orderRequest.setPageNo(2);
        orderRequest.setPageSize(50);
        orderRequest.setOrderNo("O-001");
        orderRequest.setProjectId(1L);
        orderRequest.setPlanApprovalId(2L);
        orderRequest.setVendorId(11L);
        orderRequest.setOrderType("repair");
        orderRequest.setStatus("released");
        ProjectOutsourcingIssuePageReqVO issueRequest = new ProjectOutsourcingIssuePageReqVO();
        issueRequest.setPageNo(3);
        issueRequest.setPageSize(40);
        issueRequest.setIssueNo("I-001");
        issueRequest.setOrderId(21L);
        issueRequest.setProjectId(1L);
        issueRequest.setStatus("confirmed");
        ProjectOutsourcingReceiptPageReqVO receiptRequest = new ProjectOutsourcingReceiptPageReqVO();
        receiptRequest.setPageNo(4);
        receiptRequest.setPageSize(30);
        receiptRequest.setReceiptNo("R-001");
        receiptRequest.setOrderId(21L);
        receiptRequest.setProjectId(1L);
        receiptRequest.setStatus("confirmed");
        when(orderService.getOrderPage(org.mockito.ArgumentMatchers.any())).thenReturn(PageResult.empty());
        when(issueService.getIssuePage(org.mockito.ArgumentMatchers.any())).thenReturn(PageResult.empty());
        when(receiptService.getReceiptPage(org.mockito.ArgumentMatchers.any())).thenReturn(PageResult.empty());

        orderController.getOrderPage(orderRequest);
        issueController.getIssuePage(issueRequest);
        receiptController.getReceiptPage(receiptRequest);

        ArgumentCaptor<ProjectOutsourcingOrderPageDTO> orderCaptor =
                ArgumentCaptor.forClass(ProjectOutsourcingOrderPageDTO.class);
        ArgumentCaptor<ProjectOutsourcingIssuePageDTO> issueCaptor =
                ArgumentCaptor.forClass(ProjectOutsourcingIssuePageDTO.class);
        ArgumentCaptor<ProjectOutsourcingReceiptPageDTO> receiptCaptor =
                ArgumentCaptor.forClass(ProjectOutsourcingReceiptPageDTO.class);
        verify(orderService).getOrderPage(orderCaptor.capture());
        verify(issueService).getIssuePage(issueCaptor.capture());
        verify(receiptService).getReceiptPage(receiptCaptor.capture());
        assertOrderPageDTO(orderCaptor.getValue());
        assertIssuePageDTO(issueCaptor.getValue());
        assertReceiptPageDTO(receiptCaptor.getValue());
    }

    @Test
    void testEndpointPathsAndPermissions() throws Exception {
        assertControllerContract(ProjectOutsourcingVendorController.class, "/project/outsourcing/vendor",
                contracts("createVendor", "POST /create project:outsourcing-vendor:create",
                        "updateVendor", "PUT /update project:outsourcing-vendor:update",
                        "disableVendor", "POST /disable project:outsourcing-vendor:update",
                        "deleteVendor", "DELETE /delete project:outsourcing-vendor:delete",
                        "getVendor", "GET /get project:outsourcing-vendor:query",
                        "getVendorPage", "GET /page project:outsourcing-vendor:query"));
        assertControllerContract(ProjectOutsourcingOrderController.class, "/project/outsourcing/order",
                contracts("createOrder", "POST /create project:outsourcing-order:create",
                        "updateOrder", "PUT /update project:outsourcing-order:update",
                        "deleteOrder", "DELETE /delete project:outsourcing-order:delete",
                        "releaseOrder", "POST /release project:outsourcing-order:release",
                        "cancelOrder", "POST /cancel project:outsourcing-order:cancel",
                        "getOrder", "GET /get project:outsourcing-order:query",
                        "getOrderPage", "GET /page project:outsourcing-order:query"));
        assertControllerContract(ProjectOutsourcingIssueController.class, "/project/outsourcing/issue",
                contracts("createIssue", "POST /create project:outsourcing-issue:create",
                        "updateIssue", "PUT /update project:outsourcing-issue:update",
                        "deleteIssue", "DELETE /delete project:outsourcing-issue:delete",
                        "confirmIssue", "POST /confirm project:outsourcing-issue:confirm",
                        "reverseIssue", "POST /reverse project:outsourcing-issue:reverse",
                        "getIssue", "GET /get project:outsourcing-issue:query",
                        "getIssuePage", "GET /page project:outsourcing-issue:query"));
        assertControllerContract(ProjectOutsourcingReceiptController.class, "/project/outsourcing/receipt",
                contracts("createReceipt", "POST /create project:outsourcing-receipt:create",
                        "updateReceipt", "PUT /update project:outsourcing-receipt:update",
                        "deleteReceipt", "DELETE /delete project:outsourcing-receipt:delete",
                        "confirmReceipt", "POST /confirm project:outsourcing-receipt:confirm",
                        "reverseReceipt", "POST /reverse project:outsourcing-receipt:reverse",
                        "getReceipt", "GET /get project:outsourcing-receipt:query",
                        "getReceiptPage", "GET /page project:outsourcing-receipt:query"));
        assertControllerContract(ProjectOutsourcingReconciliationController.class,
                "/project/outsourcing/reconciliation",
                contracts("createReconciliation", "POST /create project:outsourcing-reconciliation:create",
                        "updateReconciliation", "PUT /update project:outsourcing-reconciliation:update",
                        "deleteReconciliation", "DELETE /delete project:outsourcing-reconciliation:delete",
                        "confirmReconciliation", "POST /confirm project:outsourcing-reconciliation:confirm",
                        "reverseReconciliation", "POST /reverse project:outsourcing-reconciliation:reverse",
                        "getReconciliation", "GET /get project:outsourcing-reconciliation:query",
                        "getReconciliationPage", "GET /page project:outsourcing-reconciliation:query"));
    }

    @Test
    void testInvisibleAggregateDetailsReturnNullWithoutLoadingItems() {
        assertNull(orderController.getOrder(404L).getData());
        assertNull(issueController.getIssue(404L).getData());
        assertNull(receiptController.getReceipt(404L).getData());
        verify(orderService, never()).getOrderItems(404L);
        verify(issueService).getIssueDetail(404L);
        verify(receiptService, never()).getReceiptItems(404L);
    }

    @Test
    void testAllScalarControllerIdsRequirePositive() {
        for (Class<?> controller : Arrays.asList(ProjectOutsourcingVendorController.class,
                ProjectOutsourcingOrderController.class, ProjectOutsourcingIssueController.class,
                ProjectOutsourcingReceiptController.class, ProjectOutsourcingReconciliationController.class)) {
            for (Method method : controller.getDeclaredMethods()) {
                for (Parameter parameter : method.getParameters()) {
                    if (parameter.getType().equals(Long.class)) {
                        assertNotNull(parameter.getAnnotation(Positive.class),
                                controller.getSimpleName() + "." + method.getName());
                    }
                }
            }
        }
    }

    @Test
    void testActionReasonUsesUnicodeCodePointLimit() {
        ProjectOutsourcingActionReqVO action = actionRequest();
        action.setReason(repeatCodePoint(0x1F680, 500));
        assertTrue(VALIDATOR.validate(action).isEmpty());

        action.setReason(repeatCodePoint(0x1F680, 501));
        assertFalse(VALIDATOR.validate(action).isEmpty());

        action.setReason("   ");
        assertViolations(action, "reason");
    }

    @Test
    void testIdsQuantitiesTaxAndCollectionBounds() {
        ProjectOutsourcingVendorSaveReqVO vendor = vendorRequest();
        vendor.setDefaultTaxRate(BigDecimal.ZERO);
        assertValid(vendor);
        vendor.setDefaultTaxRate(new BigDecimal("100.0000"));
        assertValid(vendor);
        vendor.setId(0L);
        vendor.setDefaultTaxRate(new BigDecimal("100.0001"));
        assertViolations(vendor, "id", "defaultTaxRate");

        ProjectOutsourcingOrderSaveReqVO order = orderRequest();
        order.getItems().get(0).setTaxRate(BigDecimal.ZERO);
        assertValid(order);
        order.getItems().get(0).setTaxRate(new BigDecimal("100.0000"));
        assertValid(order);
        order.getItems().get(0).setTaxRate(new BigDecimal("-0.0001"));
        assertViolations(order, "items[0].taxRate");
        order.getItems().get(0).setTaxRate(new BigDecimal("100.0001"));
        assertViolations(order, "items[0].taxRate");
        order = orderRequest();
        order.setProjectId(0L);
        order.getItems().get(0).setPlannedQuantity(BigDecimal.ZERO);
        assertViolations(order, "projectId", "items[0].plannedQuantity");
        order.setItems(new ArrayList<>());
        assertViolations(order, "items");
        order.setItems(copies(orderItem(), 51));
        assertViolations(order, "items");

        ProjectOutsourcingIssueCreateReqVO issue = issueCreateRequest();
        issue.setOrderId(0L);
        issue.getItems().get(0).setQuantity(BigDecimal.ZERO);
        assertViolations(issue, "orderId", "items[0].quantity");
        issue = issueCreateRequest();
        issue.setItems(new ArrayList<>());
        assertViolations(issue, "items");
        issue.setItems(copies(issueItem(), 51));
        assertViolations(issue, "items");

        ProjectOutsourcingReceiptCreateReqVO receipt = receiptCreateRequest();
        receipt.getItems().get(0).getConsumptions().get(0).setIssueItemId(0L);
        receipt.getItems().get(0).setQuantity(BigDecimal.ZERO);
        assertViolations(receipt, "items[0].quantity", "items[0].consumptions[0].issueItemId");
        receipt = receiptCreateRequest();
        receipt.getItems().get(0).getConsumptions().get(0).setQuantity(BigDecimal.ZERO);
        assertViolations(receipt, "items[0].consumptions[0].quantity");
        receipt = receiptCreateRequest();
        receipt.getItems().get(0).setConsumptions(new ArrayList<>());
        assertViolations(receipt, "items[0].consumptions");
        receipt.getItems().get(0).setConsumptions(copies(consumption(), 51));
        assertViolations(receipt, "items[0].consumptions");
        receipt = receiptCreateRequest();
        receipt.setItems(new ArrayList<>());
        assertViolations(receipt, "items");
        receipt.setItems(copies(receiptItem(), 51));
        assertViolations(receipt, "items");

        ProjectOutsourcingReconciliationCreateReqVO reconciliation = reconciliationCreateRequest();
        reconciliation.setOrderId(0L);
        reconciliation.getLosses().get(0).setQuantity(BigDecimal.ZERO);
        assertViolations(reconciliation, "orderId", "losses[0].quantity");
        reconciliation = reconciliationCreateRequest();
        reconciliation.setLosses(new ArrayList<>());
        assertViolations(reconciliation, "losses");
        reconciliation.setLosses(copies(reconciliationLoss(), 51));
        assertViolations(reconciliation, "losses");
    }

    @Test
    void testPageRequestsKeepSafePageBoundsAndPositiveFilters() {
        List<Object> pages = Arrays.asList(new ProjectOutsourcingVendorPageReqVO(),
                new ProjectOutsourcingOrderPageReqVO(), new ProjectOutsourcingIssuePageReqVO(),
                new ProjectOutsourcingReceiptPageReqVO(), new ProjectOutsourcingReconciliationPageReqVO());
        for (Object page : pages) {
            cn.iocoder.yudao.framework.common.pojo.PageParam pageParam =
                    (cn.iocoder.yudao.framework.common.pojo.PageParam) page;
            pageParam.setPageNo(1);
            pageParam.setPageSize(200);
            assertValid(page);
            pageParam.setPageNo(0);
            pageParam.setPageSize(201);
            assertViolations(page, "pageNo", "pageSize");
        }

        ProjectOutsourcingOrderPageReqVO orderPage = new ProjectOutsourcingOrderPageReqVO();
        orderPage.setProjectId(0L);
        assertViolations(orderPage, "projectId");
    }

    private void assertControllerContract(Class<?> controller, String basePath,
                                          Map<String, String> expected) throws Exception {
        assertEquals(basePath, controller.getAnnotation(RequestMapping.class).value()[0]);
        for (Map.Entry<String, String> entry : expected.entrySet()) {
            Method method = Arrays.stream(controller.getDeclaredMethods())
                    .filter(candidate -> candidate.getName().equals(entry.getKey()))
                    .findFirst().orElseThrow(() -> new AssertionError("Missing endpoint " + entry.getKey()));
            String[] parts = entry.getValue().split(" ", 3);
            assertEquals(parts[0] + " " + parts[1], mapping(method), entry.getKey());
            PreAuthorize permission = method.getAnnotation(PreAuthorize.class);
            assertEquals("@ss.hasPermission('" + parts[2] + "')",
                    permission == null ? null : permission.value(), entry.getKey());
        }
    }

    private String mapping(Method method) {
        if (method.isAnnotationPresent(PostMapping.class)) {
            return "POST " + method.getAnnotation(PostMapping.class).value()[0];
        }
        if (method.isAnnotationPresent(PutMapping.class)) {
            return "PUT " + method.getAnnotation(PutMapping.class).value()[0];
        }
        if (method.isAnnotationPresent(DeleteMapping.class)) {
            return "DELETE " + method.getAnnotation(DeleteMapping.class).value()[0];
        }
        if (method.isAnnotationPresent(GetMapping.class)) {
            return "GET " + method.getAnnotation(GetMapping.class).value()[0];
        }
        throw new AssertionError("Missing mapping on " + method.getName());
    }

    private Map<String, String> contracts(String... values) {
        Map<String, String> result = new LinkedHashMap<>();
        for (int index = 0; index < values.length; index += 2) {
            result.put(values[index], values[index + 1]);
        }
        return result;
    }

    private void assertVendorSaveDTO(ProjectOutsourcingVendorSaveDTO value) {
        assertEquals(11L, value.getId());
        assertEquals("V-001", value.getVendorCode());
        assertEquals("Vendor A", value.getName());
        assertEquals("Alice", value.getContactName());
        assertEquals("13800000000", value.getContactPhone());
        assertEquals("TAX-001", value.getTaxNumber());
        assertEquals(new BigDecimal("13.0000"), value.getDefaultTaxRate());
        assertEquals("vendor remark", value.getRemark());
    }

    private void assertOrderSaveDTO(ProjectOutsourcingOrderSaveDTO value) {
        assertEquals(21L, value.getId());
        assertEquals("O-001", value.getOrderNo());
        assertEquals(1L, value.getProjectId());
        assertEquals(2L, value.getPlanApprovalId());
        assertEquals(11L, value.getVendorId());
        assertEquals("repair", value.getOrderType());
        assertEquals(LocalDate.of(2026, 7, 1), value.getPlannedStartDate());
        assertEquals(LocalDate.of(2026, 7, 31), value.getPlannedEndDate());
        assertEquals("order remark", value.getRemark());
        assertEquals(1, value.getItems().size());
        assertEquals(22L, value.getItems().get(0).getId());
        assertEquals("output", value.getItems().get(0).getItemRole());
        assertEquals(20L, value.getItems().get(0).getReturnOfItemId());
        assertEquals(31L, value.getItems().get(0).getMaterialId());
        assertEquals(new BigDecimal("2.0000"), value.getItems().get(0).getPlannedQuantity());
        assertEquals("repaired_return", value.getItems().get(0).getSettlementBasis());
        assertEquals(new BigDecimal("10.00"), value.getItems().get(0).getTaxIncludedUnitPrice());
        assertEquals(new BigDecimal("13.0000"), value.getItems().get(0).getTaxRate());
    }

    private void assertIssueCreateDTO(ProjectOutsourcingIssueCreateDTO value) {
        assertEquals("I-001", value.getIssueNo());
        assertEquals(21L, value.getOrderId());
        assertEquals("request-issue-create", value.getRequestId());
        assertEquals("issue create", value.getRemark());
        assertEquals(51L, value.getItems().get(0).getOrderItemId());
        assertEquals(new BigDecimal("1.0000"), value.getItems().get(0).getQuantity());
        assertEquals("WH-A", value.getItems().get(0).getSourceWarehouseCode());
    }

    private void assertIssueUpdateDTO(ProjectOutsourcingIssueUpdateDTO value) {
        assertEquals(41L, value.getId());
        assertEquals("request-issue-update", value.getRequestId());
        assertEquals("issue update", value.getRemark());
        assertEquals(51L, value.getItems().get(0).getOrderItemId());
        assertEquals(new BigDecimal("1.0000"), value.getItems().get(0).getQuantity());
        assertEquals("WH-A", value.getItems().get(0).getSourceWarehouseCode());
    }

    private void assertReceiptCreateDTO(ProjectOutsourcingReceiptCreateDTO value) {
        assertEquals("R-001", value.getReceiptNo());
        assertEquals(21L, value.getOrderId());
        assertEquals("request-receipt-create", value.getRequestId());
        assertEquals("receipt create", value.getRemark());
        assertReceiptItemDTO(value.getItems().get(0));
    }

    private void assertReceiptUpdateDTO(ProjectOutsourcingReceiptUpdateDTO value) {
        assertEquals(61L, value.getId());
        assertEquals("request-receipt-update", value.getRequestId());
        assertEquals("receipt update", value.getRemark());
        assertReceiptItemDTO(value.getItems().get(0));
    }

    private void assertReceiptItemDTO(
            cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReceiptItemDTO value) {
        assertEquals(71L, value.getOrderItemId());
        assertEquals("output", value.getItemType());
        assertEquals(new BigDecimal("1.0000"), value.getQuantity());
        assertEquals("WH-B", value.getTargetWarehouseCode());
        assertEquals(81L, value.getConsumptions().get(0).getIssueItemId());
        assertEquals(new BigDecimal("0.5000"), value.getConsumptions().get(0).getQuantity());
    }

    private void assertActionDTO(ProjectOutsourcingActionDTO value) {
        assertEquals("request-action", value.getRequestId());
        assertEquals("approved", value.getReason());
    }

    private void assertOrderPageDTO(ProjectOutsourcingOrderPageDTO value) {
        assertEquals(2, value.getPageNo());
        assertEquals(50, value.getPageSize());
        assertEquals("O-001", value.getOrderNo());
        assertEquals(1L, value.getProjectId());
        assertEquals(2L, value.getPlanApprovalId());
        assertEquals(11L, value.getVendorId());
        assertEquals("repair", value.getOrderType());
        assertEquals("released", value.getStatus());
    }

    private void assertIssuePageDTO(ProjectOutsourcingIssuePageDTO value) {
        assertEquals(3, value.getPageNo());
        assertEquals(40, value.getPageSize());
        assertEquals("I-001", value.getIssueNo());
        assertEquals(21L, value.getOrderId());
        assertEquals(1L, value.getProjectId());
        assertEquals("confirmed", value.getStatus());
    }

    private void assertReceiptPageDTO(ProjectOutsourcingReceiptPageDTO value) {
        assertEquals(4, value.getPageNo());
        assertEquals(30, value.getPageSize());
        assertEquals("R-001", value.getReceiptNo());
        assertEquals(21L, value.getOrderId());
        assertEquals(1L, value.getProjectId());
        assertEquals("confirmed", value.getStatus());
    }

    private void assertReconciliationCreateDTO(ProjectOutsourcingReconciliationCreateDTO value) {
        assertEquals("RC-001", value.getReconciliationNo());
        assertEquals(21L, value.getOrderId());
        assertEquals("request-reconciliation-create", value.getRequestId());
        assertEquals("reconciliation create", value.getRemark());
        assertEquals(new BigDecimal("-5.00"), value.getAdjustmentAmount());
        assertEquals("manual adjustment", value.getAdjustmentReason());
        assertEquals(22L, value.getLosses().get(0).getOrderItemId());
        assertEquals(new BigDecimal("1.0000"), value.getLosses().get(0).getQuantity());
        assertEquals("vendor", value.getLosses().get(0).getResponsibility());
        assertEquals("damaged", value.getLosses().get(0).getReason());
    }

    private void assertReconciliationUpdateDTO(ProjectOutsourcingReconciliationUpdateDTO value) {
        assertEquals(91L, value.getId());
        assertEquals("request-reconciliation-update", value.getRequestId());
        assertEquals("reconciliation update", value.getRemark());
        assertEquals(new BigDecimal("-5.00"), value.getAdjustmentAmount());
        assertEquals("manual adjustment", value.getAdjustmentReason());
        assertEquals(22L, value.getLosses().get(0).getOrderItemId());
        assertEquals(new BigDecimal("1.0000"), value.getLosses().get(0).getQuantity());
        assertEquals("vendor", value.getLosses().get(0).getResponsibility());
        assertEquals("damaged", value.getLosses().get(0).getReason());
    }

    private void assertReconciliationPageDTO(ProjectOutsourcingReconciliationPageDTO value) {
        assertEquals(2, value.getPageNo());
        assertEquals(50, value.getPageSize());
        assertEquals("RC-001", value.getReconciliationNo());
        assertEquals(21L, value.getOrderId());
        assertEquals(1L, value.getProjectId());
        assertEquals("confirmed", value.getStatus());
    }

    private void assertViolations(Object bean, String... paths) {
        Set<? extends ConstraintViolation<?>> violations = VALIDATOR.validate(bean);
        for (String path : paths) {
            assertTrue(violations.stream().anyMatch(item -> item.getPropertyPath().toString().equals(path)),
                    path + " violations were " + violations);
        }
    }

    private void assertValid(Object bean) {
        assertTrue(VALIDATOR.validate(bean).isEmpty(), "violations were " + VALIDATOR.validate(bean));
    }

    private ProjectOutsourcingVendorSaveReqVO vendorRequest() {
        ProjectOutsourcingVendorSaveReqVO request = new ProjectOutsourcingVendorSaveReqVO();
        request.setId(11L);
        request.setVendorCode("V-001");
        request.setName("Vendor A");
        request.setContactName("Alice");
        request.setContactPhone("13800000000");
        request.setTaxNumber("TAX-001");
        request.setDefaultTaxRate(new BigDecimal("13.0000"));
        request.setRemark("vendor remark");
        return request;
    }

    private ProjectOutsourcingOrderSaveReqVO orderRequest() {
        ProjectOutsourcingOrderSaveReqVO request = new ProjectOutsourcingOrderSaveReqVO();
        request.setId(21L);
        request.setOrderNo("O-001");
        request.setProjectId(1L);
        request.setPlanApprovalId(2L);
        request.setVendorId(11L);
        request.setOrderType("repair");
        request.setPlannedStartDate(LocalDate.of(2026, 7, 1));
        request.setPlannedEndDate(LocalDate.of(2026, 7, 31));
        request.setRemark("order remark");
        request.setItems(Collections.singletonList(orderItem()));
        return request;
    }

    private ProjectOutsourcingOrderItemReqVO orderItem() {
        ProjectOutsourcingOrderItemReqVO item = new ProjectOutsourcingOrderItemReqVO();
        item.setId(22L);
        item.setItemRole("output");
        item.setReturnOfItemId(20L);
        item.setMaterialId(31L);
        item.setPlannedQuantity(new BigDecimal("2.0000"));
        item.setSettlementBasis("repaired_return");
        item.setTaxIncludedUnitPrice(new BigDecimal("10.00"));
        item.setTaxRate(new BigDecimal("13.0000"));
        return item;
    }

    private ProjectOutsourcingIssueCreateReqVO issueCreateRequest() {
        ProjectOutsourcingIssueCreateReqVO request = new ProjectOutsourcingIssueCreateReqVO();
        request.setIssueNo("I-001");
        request.setOrderId(21L);
        request.setRequestId("request-issue-create");
        request.setRemark("issue create");
        request.setItems(Collections.singletonList(issueItem()));
        return request;
    }

    private ProjectOutsourcingIssueUpdateReqVO issueUpdateRequest() {
        ProjectOutsourcingIssueUpdateReqVO request = new ProjectOutsourcingIssueUpdateReqVO();
        request.setId(41L);
        request.setRequestId("request-issue-update");
        request.setRemark("issue update");
        request.setItems(Collections.singletonList(issueItem()));
        return request;
    }

    private ProjectOutsourcingIssueItemReqVO issueItem() {
        ProjectOutsourcingIssueItemReqVO item = new ProjectOutsourcingIssueItemReqVO();
        item.setOrderItemId(51L);
        item.setQuantity(new BigDecimal("1.0000"));
        item.setSourceWarehouseCode("WH-A");
        return item;
    }

    private ProjectOutsourcingReceiptCreateReqVO receiptCreateRequest() {
        ProjectOutsourcingReceiptCreateReqVO request = new ProjectOutsourcingReceiptCreateReqVO();
        request.setReceiptNo("R-001");
        request.setOrderId(21L);
        request.setRequestId("request-receipt-create");
        request.setRemark("receipt create");
        request.setItems(Collections.singletonList(receiptItem()));
        return request;
    }

    private ProjectOutsourcingReceiptUpdateReqVO receiptUpdateRequest() {
        ProjectOutsourcingReceiptUpdateReqVO request = new ProjectOutsourcingReceiptUpdateReqVO();
        request.setId(61L);
        request.setRequestId("request-receipt-update");
        request.setRemark("receipt update");
        request.setItems(Collections.singletonList(receiptItem()));
        return request;
    }

    private ProjectOutsourcingReceiptItemReqVO receiptItem() {
        ProjectOutsourcingReceiptItemReqVO item = new ProjectOutsourcingReceiptItemReqVO();
        item.setOrderItemId(71L);
        item.setItemType("output");
        item.setQuantity(new BigDecimal("1.0000"));
        item.setTargetWarehouseCode("WH-B");
        item.setConsumptions(Collections.singletonList(consumption()));
        return item;
    }

    private ProjectOutsourcingConsumptionReqVO consumption() {
        ProjectOutsourcingConsumptionReqVO consumption = new ProjectOutsourcingConsumptionReqVO();
        consumption.setIssueItemId(81L);
        consumption.setQuantity(new BigDecimal("0.5000"));
        return consumption;
    }

    private ProjectOutsourcingActionReqVO actionRequest() {
        ProjectOutsourcingActionReqVO request = new ProjectOutsourcingActionReqVO();
        request.setRequestId("request-action");
        request.setReason("approved");
        return request;
    }

    private ProjectOutsourcingReconciliationCreateReqVO reconciliationCreateRequest() {
        ProjectOutsourcingReconciliationCreateReqVO request =
                new ProjectOutsourcingReconciliationCreateReqVO();
        request.setReconciliationNo("RC-001");
        request.setOrderId(21L);
        request.setRequestId("request-reconciliation-create");
        request.setRemark("reconciliation create");
        request.setLosses(Collections.singletonList(reconciliationLoss()));
        request.setAdjustmentAmount(new BigDecimal("-5.00"));
        request.setAdjustmentReason("manual adjustment");
        return request;
    }

    private ProjectOutsourcingReconciliationUpdateReqVO reconciliationUpdateRequest() {
        ProjectOutsourcingReconciliationUpdateReqVO request =
                new ProjectOutsourcingReconciliationUpdateReqVO();
        request.setId(91L);
        request.setRequestId("request-reconciliation-update");
        request.setRemark("reconciliation update");
        request.setLosses(Collections.singletonList(reconciliationLoss()));
        request.setAdjustmentAmount(new BigDecimal("-5.00"));
        request.setAdjustmentReason("manual adjustment");
        return request;
    }

    private ProjectOutsourcingReconciliationLossReqVO reconciliationLoss() {
        ProjectOutsourcingReconciliationLossReqVO loss = new ProjectOutsourcingReconciliationLossReqVO();
        loss.setOrderItemId(22L);
        loss.setQuantity(new BigDecimal("1.0000"));
        loss.setResponsibility("vendor");
        loss.setReason("damaged");
        return loss;
    }

    private <T> List<T> copies(T value, int count) {
        return new ArrayList<>(Collections.nCopies(count, value));
    }

    private String repeatCodePoint(int codePoint, int count) {
        StringBuilder value = new StringBuilder();
        for (int index = 0; index < count; index++) {
            value.appendCodePoint(codePoint);
        }
        return value.toString();
    }

}
