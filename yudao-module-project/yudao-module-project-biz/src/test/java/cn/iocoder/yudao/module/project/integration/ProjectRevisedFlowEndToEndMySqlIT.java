package cn.iocoder.yudao.module.project.integration;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.controller.admin.contract.vo.ProjectContractSaveReqVO;
import cn.iocoder.yudao.module.project.controller.admin.delivery.vo.ProjectDeliverySignoffSaveReqVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectProductInboundSaveReqVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectProductOutboundSaveReqVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptanceSaveReqVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectReworkFinishReqVO;
import cn.iocoder.yudao.module.project.controller.admin.technical.vo.ProjectTechnicalPrepareSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.contract.ProjectContractDO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductInboundDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductOutboundDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockBalanceDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockLedgerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.operationlog.ProjectOperationLogDO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessHandoverReviewDO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceRecordDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectReworkRecordDO;
import cn.iocoder.yudao.module.project.dal.dataobject.receipt.ProjectReceiptRecordDO;
import cn.iocoder.yudao.module.project.dal.mysql.contract.ProjectContractMapper;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostLedgerMapper;
import cn.iocoder.yudao.module.project.dal.mysql.delivery.ProjectDeliverySignoffMapper;
import cn.iocoder.yudao.module.project.dal.mysql.dispatch.ProjectDispatchHistoryMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductInboundMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductOutboundMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockBalanceMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockLedgerMapper;
import cn.iocoder.yudao.module.project.dal.mysql.operationlog.ProjectOperationLogMapper;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessHandoverReviewMapper;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceRecordMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectReworkRecordMapper;
import cn.iocoder.yudao.module.project.dal.mysql.receipt.ProjectReceiptRecordMapper;
import cn.iocoder.yudao.module.project.dal.mysql.technical.ProjectTechnicalPrepareMapper;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceProgressEnum;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceTypeEnum;
import cn.iocoder.yudao.module.project.enums.ProjectContractStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectDeliverySignoffStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectInboundStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectMainStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectOutboundStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectProcessHandoverStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectProcessStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectReworkStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectTechnicalPrepareStatusEnum;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.contract.ProjectContractBindingService;
import cn.iocoder.yudao.module.project.service.contract.ProjectContractBindingServiceImpl;
import cn.iocoder.yudao.module.project.service.contract.ProjectContractService;
import cn.iocoder.yudao.module.project.service.contract.ProjectContractServiceImpl;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostLedgerServiceImpl;
import cn.iocoder.yudao.module.project.service.delivery.ProjectDeliverySignoffService;
import cn.iocoder.yudao.module.project.service.delivery.ProjectDeliverySignoffServiceImpl;
import cn.iocoder.yudao.module.project.service.dispatch.ProjectDispatchHistoryServiceImpl;
import cn.iocoder.yudao.module.project.service.lifecycle.ProjectLifecycleServiceImpl;
import cn.iocoder.yudao.module.project.service.lifecycle.ProjectLifecycleTransitionPolicy;
import cn.iocoder.yudao.module.project.service.material.ProjectFulfillmentProgressServiceImpl;
import cn.iocoder.yudao.module.project.service.material.ProjectProductInboundService;
import cn.iocoder.yudao.module.project.service.material.ProjectProductInboundServiceImpl;
import cn.iocoder.yudao.module.project.service.material.ProjectProductOutboundService;
import cn.iocoder.yudao.module.project.service.material.ProjectProductOutboundServiceImpl;
import cn.iocoder.yudao.module.project.service.material.ProjectStockBalanceServiceImpl;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogServiceImpl;
import cn.iocoder.yudao.module.project.service.process.ProjectProcessHandoverService;
import cn.iocoder.yudao.module.project.service.process.ProjectProcessHandoverServiceImpl;
import cn.iocoder.yudao.module.project.service.process.ProjectProcessProgressService;
import cn.iocoder.yudao.module.project.service.process.ProjectProcessTaskService;
import cn.iocoder.yudao.module.project.service.process.ProjectProcessTaskServiceImpl;
import cn.iocoder.yudao.module.project.service.quality.ProjectAcceptanceProgressServiceImpl;
import cn.iocoder.yudao.module.project.service.quality.ProjectAcceptanceService;
import cn.iocoder.yudao.module.project.service.quality.ProjectAcceptanceApplicationService;
import cn.iocoder.yudao.module.project.service.quality.ProjectAcceptanceServiceImpl;
import cn.iocoder.yudao.module.project.service.quality.ProjectReworkService;
import cn.iocoder.yudao.module.project.service.quality.ProjectReworkServiceImpl;
import cn.iocoder.yudao.module.project.service.technical.ProjectTechnicalPrepareService;
import cn.iocoder.yudao.module.project.service.technical.ProjectTechnicalPrepareServiceImpl;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.annotation.Resource;
import javax.sql.DataSource;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Import({ProjectTechnicalPrepareServiceImpl.class,
        ProjectProcessTaskServiceImpl.class, ProjectProcessHandoverServiceImpl.class,
        ProjectProcessProgressService.class, ProjectDispatchHistoryServiceImpl.class,
        ProjectLifecycleServiceImpl.class, ProjectLifecycleTransitionPolicy.class,
        ProjectOperationLogServiceImpl.class,
        ProjectAcceptanceServiceImpl.class, ProjectAcceptanceProgressServiceImpl.class,
        ProjectReworkServiceImpl.class, ProjectCostLedgerServiceImpl.class,
        ProjectFulfillmentProgressServiceImpl.class, ProjectProductInboundServiceImpl.class,
        ProjectProductOutboundServiceImpl.class, ProjectStockBalanceServiceImpl.class,
        ProjectDeliverySignoffServiceImpl.class,
        ProjectContractServiceImpl.class, ProjectContractBindingServiceImpl.class})
class ProjectRevisedFlowEndToEndMySqlIT extends BaseDbUnitTest {

    private static final Long TENANT_ID = 930079L;
    private static final Long TEST_OPERATOR_USER_ID = 900L;
    private static final String WAREHOUSE_CODE = "finished-goods";
    private static final LocalDate FLOW_DATE = LocalDate.of(2026, 7, 14);

    @Resource
    private ProjectTechnicalPrepareService projectTechnicalPrepareService;
    @Resource
    private ProjectProcessTaskService projectProcessTaskService;
    @Resource
    private ProjectProcessHandoverService projectProcessHandoverService;
    @Resource
    private ProjectAcceptanceService projectAcceptanceService;
    @Resource
    private ProjectReworkService projectReworkService;
    @Resource
    private ProjectProductInboundService projectProductInboundService;
    @Resource
    private ProjectProductOutboundService projectProductOutboundService;
    @Resource
    private ProjectDeliverySignoffService projectDeliverySignoffService;
    @Resource
    private ProjectContractService projectContractService;
    @Resource
    private ProjectContractBindingService projectContractBindingService;

    @Resource
    private ProjectBaseMapper projectBaseMapper;
    @Resource
    private ProjectTechnicalPrepareMapper projectTechnicalPrepareMapper;
    @Resource
    private ProjectProcessTaskMapper projectProcessTaskMapper;
    @Resource
    private ProjectProcessHandoverReviewMapper projectProcessHandoverReviewMapper;
    @Resource
    private ProjectAcceptanceRecordMapper projectAcceptanceRecordMapper;
    @Resource
    private ProjectReworkRecordMapper projectReworkRecordMapper;
    @Resource
    private ProjectMaterialMapper projectMaterialMapper;
    @Resource
    private ProjectProductInboundMapper projectProductInboundMapper;
    @Resource
    private ProjectProductOutboundMapper projectProductOutboundMapper;
    @Resource
    private ProjectStockBalanceMapper projectStockBalanceMapper;
    @Resource
    private ProjectStockLedgerMapper projectStockLedgerMapper;
    @Resource
    private ProjectDeliverySignoffMapper projectDeliverySignoffMapper;
    @Resource
    private ProjectContractMapper projectContractMapper;

    @BeforeEach
    void setTenantContext() {
        TenantContextHolder.setTenantId(TENANT_ID);
    }

    @AfterEach
    void clearTenantContext() {
        TenantContextHolder.clear();
    }
    @Resource
    private ProjectCostLedgerMapper projectCostLedgerMapper;
    @Resource
    private ProjectReceiptRecordMapper projectReceiptRecordMapper;
    @Resource
    private ProjectOperationLogMapper projectOperationLogMapper;
    @Resource
    private ProjectDispatchHistoryMapper projectDispatchHistoryMapper;
    @Resource
    private DataSource dataSource;

    @MockBean
    private cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseLockService monthlyExpenseLockService;
    @MockBean
    private cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpenseAllocationService monthlyExpenseAllocationService;
    @MockBean
    private ProjectCustomIndexService projectCustomIndexService;
    // 此旧流程测试隔离初验申请边界；PH2-021 完成事务由 ProjectProcessFinishAcceptanceMySqlIT 验证。
    @MockBean
    private ProjectAcceptanceApplicationService projectAcceptanceApplicationService;

    @Test
    void testCompleteRevisedFlowKeepsFinancialFactsOnOrders() {
        ProjectBaseDO primaryOrder = createOrder("E2E-ORDER-001", "100.0000");
        ProjectBaseDO secondaryOrder = createOrder("E2E-ORDER-002", "1.0000");
        seedFinancialFacts(primaryOrder.getId(), 1L);
        seedFinancialFacts(secondaryOrder.getId(), 2L);

        Long technicalId = projectTechnicalPrepareService.createTechnicalPrepare(
                TEST_OPERATOR_USER_ID, technicalReq(primaryOrder.getId()));
        projectTechnicalPrepareService.confirmTechnicalPrepare(900L, technicalId, "技术确认通过");
        assertEquals(ProjectTechnicalPrepareStatusEnum.CONFIRMED.getStatus(),
                projectTechnicalPrepareMapper.selectById(technicalId).getStatus());
        assertProjectStatus(primaryOrder.getId(), ProjectMainStatusEnum.TECHNICAL_CONFIRMED);

        ProjectProcessTaskDO firstTask = createTask(primaryOrder.getId(), 1, "CUT");
        ProjectProcessTaskDO finalTask = createTask(primaryOrder.getId(), 2, "ASSEMBLY");
        projectProcessTaskService.assignProcessTask(firstTask.getId(), 10L, 101L, 900L, "首序派工");
        projectProcessTaskService.assignProcessTask(finalTask.getId(), 20L, 202L, 900L, "末序派工");
        assertEquals(2, projectDispatchHistoryMapper.selectList(
                new LambdaQueryWrapper<>()).size());
        assertProjectStatus(primaryOrder.getId(), ProjectMainStatusEnum.DISPATCHED);

        projectProcessTaskService.startProcessTask(firstTask.getId(), 101L);
        assertProjectStatus(primaryOrder.getId(), ProjectMainStatusEnum.PRODUCING);
        projectProcessTaskService.finishProcessTask(firstTask.getId(), 101L,
                Collections.singletonList("/e2e/process-1.pdf"), "首序提交");
        ProjectProcessHandoverReviewDO roundOne = latestReview(firstTask.getId(), finalTask.getId());
        assertEquals(1, roundOne.getReviewRound());
        projectProcessHandoverService.reject(roundOne.getId(), 202L, "尺寸不符");
        assertEquals(ProjectProcessStatusEnum.IN_PROGRESS.getStatus(),
                projectProcessTaskMapper.selectById(firstTask.getId()).getStatus());

        projectProcessTaskService.finishProcessTask(firstTask.getId(), 101L,
                Collections.singletonList("/e2e/process-1-fixed.pdf"), "整改后重提");
        ProjectProcessHandoverReviewDO roundTwo = latestReview(firstTask.getId(), finalTask.getId());
        assertEquals(2, roundTwo.getReviewRound());
        projectProcessHandoverService.approve(roundTwo.getId(), 202L, "复核通过");
        assertEquals(ProjectProcessHandoverStatusEnum.APPROVED.getStatus(),
                projectProcessHandoverReviewMapper.selectById(roundTwo.getId()).getStatus());
        projectProcessTaskService.startProcessTask(finalTask.getId(), 202L);
        projectProcessTaskService.finishProcessTask(finalTask.getId(), 202L,
                Collections.emptyList(), "生产完成");
        assertProjectStatus(primaryOrder.getId(), ProjectMainStatusEnum.PENDING_ACCEPTANCE);

        ProjectMaterialDO material = createMaterial();
        Long acceptance40Id = projectAcceptanceService.createAcceptance(301L,
                initialAcceptanceReq("E2E-ACC-040", primaryOrder.getId(), "40.0000", "0.0000"));
        assertEquals(ProjectAcceptanceProgressEnum.PARTIAL.getProgress(),
                projectBaseMapper.selectById(primaryOrder.getId()).getAcceptanceStatus());
        Long inbound40Id = projectProductInboundService.createProductInbound(inboundReq(
                "E2E-IN-040", primaryOrder.getId(), material.getId(),
                Collections.singletonList(acceptance40Id), Collections.singletonList("40.0000")));
        projectProductInboundService.confirmProductInbound(inbound40Id, TEST_OPERATOR_USER_ID);
        assertEquals(ProjectInboundStatusEnum.CONFIRMED.getStatus(),
                projectProductInboundMapper.selectById(inbound40Id).getStatus());
        assertStock(primaryOrder.getId(), material.getId(), "40.0000");

        Long mixedAcceptanceId = projectAcceptanceService.createAcceptance(302L,
                initialAcceptanceReq("E2E-ACC-060", primaryOrder.getId(), "50.0000", "10.0000"));
        ProjectReworkRecordDO rework = projectReworkRecordMapper.selectOne(
                new LambdaQueryWrapper<ProjectReworkRecordDO>()
                        .eq(ProjectReworkRecordDO::getAcceptanceId, mixedAcceptanceId));
        assertNotNull(rework);
        ProjectReworkFinishReqVO finishReqVO = new ProjectReworkFinishReqVO();
        finishReqVO.setCostAmount(new BigDecimal("12.34"));
        finishReqVO.setRemark("返修完成，进入复验");
        projectReworkService.finishRework(rework.getId(), TEST_OPERATOR_USER_ID, finishReqVO);
        assertEquals(ProjectReworkStatusEnum.PENDING_RECHECK.getStatus(),
                projectReworkRecordMapper.selectById(rework.getId()).getStatus());

        Long reinspectionId = projectAcceptanceService.createAcceptance(303L,
                reinspectionReq("E2E-RECHECK-010", primaryOrder.getId(), mixedAcceptanceId, rework.getId()));
        assertEquals(ProjectAcceptanceProgressEnum.COMPLETED.getProgress(),
                projectBaseMapper.selectById(primaryOrder.getId()).getAcceptanceStatus());
        assertProjectStatus(primaryOrder.getId(), ProjectMainStatusEnum.PARTIAL_INBOUND);
        Long inbound60Id = projectProductInboundService.createProductInbound(inboundReq(
                "E2E-IN-060", primaryOrder.getId(), material.getId(),
                Arrays.asList(mixedAcceptanceId, reinspectionId), Arrays.asList("50.0000", "10.0000")));
        projectProductInboundService.confirmProductInbound(inbound60Id, TEST_OPERATOR_USER_ID);
        assertProjectStatus(primaryOrder.getId(), ProjectMainStatusEnum.PENDING_OUTBOUND);
        assertStock(primaryOrder.getId(), material.getId(), "100.0000");

        Long outboundId = projectProductOutboundService.createProductOutbound(
                outboundReq(primaryOrder.getId(), material.getId()));
        projectProductOutboundService.confirmProductOutbound(outboundId, TEST_OPERATOR_USER_ID);
        assertEquals(ProjectOutboundStatusEnum.CONFIRMED.getStatus(),
                projectProductOutboundMapper.selectById(outboundId).getStatus());
        assertProjectStatus(primaryOrder.getId(), ProjectMainStatusEnum.DELIVERED);
        assertStock(primaryOrder.getId(), material.getId(), "0.0000");

        Long signoffId = projectDeliverySignoffService.createSignoff(401L,
                signoffReq(primaryOrder.getId(), outboundId));
        assertEquals(ProjectDeliverySignoffStatusEnum.SIGNED.getStatus(),
                projectDeliverySignoffMapper.selectById(signoffId).getStatus());
        assertProjectStatus(primaryOrder.getId(), ProjectMainStatusEnum.WARRANTY);

        assertBigDecimal("100.0000",
                projectAcceptanceRecordMapper.sumEffectiveInitialBatchQtyByProjectId(primaryOrder.getId()));
        assertBigDecimal("100.0000",
                projectAcceptanceRecordMapper.sumEffectiveQualifiedQtyByProjectId(primaryOrder.getId()));
        assertEquals(3, acceptanceRecords(primaryOrder.getId()).size());
        assertEquals(1, reworkRecords(primaryOrder.getId()).size());
        assertEquals(2, inboundDocuments(primaryOrder.getId()).size());
        assertEquals(1, outboundDocuments(primaryOrder.getId()).size());
        assertStockLedger(primaryOrder.getId());

        Map<String, Object> primaryBeforeContract = financialSnapshot(primaryOrder.getId());
        Map<String, Object> secondaryBeforeContract = financialSnapshot(secondaryOrder.getId());
        Long sourceContractId = createContract("E2E-CONTRACT-A", Arrays.asList("/e2e/a.pdf", "/e2e/b.pdf"));
        Long targetContractId = createContract("E2E-CONTRACT-B", Collections.singletonList("/e2e/c.pdf"));
        projectContractBindingService.bind(sourceContractId, primaryOrder.getId(), 501L);
        projectContractBindingService.bind(sourceContractId, secondaryOrder.getId(), 501L);
        assertEquals(Arrays.asList(primaryOrder.getId(), secondaryOrder.getId()),
                projectContractBindingService.getProjectIdsByContractIds(
                        Collections.singletonList(sourceContractId)).get(sourceContractId));
        projectContractBindingService.transfer(primaryOrder.getId(), targetContractId,
                "客户合同主体调整", 501L);

        Map<Long, List<Long>> associations = projectContractBindingService.getProjectIdsByContractIds(
                Arrays.asList(sourceContractId, targetContractId));
        assertEquals(Collections.singletonList(secondaryOrder.getId()), associations.get(sourceContractId));
        assertEquals(Collections.singletonList(primaryOrder.getId()), associations.get(targetContractId));
        assertEquals(primaryBeforeContract, financialSnapshot(primaryOrder.getId()));
        assertEquals(secondaryBeforeContract, financialSnapshot(secondaryOrder.getId()));
        assertContractIsolation(sourceContractId, targetContractId, primaryOrder.getId(), secondaryOrder.getId());
        assertLifecycleLogs(primaryOrder.getId());
    }

    private ProjectBaseDO createOrder(String projectCode, String productQty) {
        ProjectBaseDO project = ProjectBaseDO.builder()
                .projectCode(projectCode)
                .projectName(projectCode)
                .productQty(new BigDecimal(productQty))
                .productUnit("set")
                .ownerUserId(900L)
                .ownerDeptId(90L)
                .status(ProjectMainStatusEnum.OPENED.getStatus())
                .acceptanceStatus(ProjectAcceptanceProgressEnum.PENDING.getProgress())
                .progressPercent(BigDecimal.ZERO.setScale(4))
                .contractAmount(new BigDecimal("1000.00"))
                .receivedAmount(new BigDecimal("300.00"))
                .totalCostAmount(new BigDecimal("200.00"))
                .profitAmount(new BigDecimal("800.00"))
                .profitRate(new BigDecimal("0.8000"))
                .build();
        projectBaseMapper.insert(project);
        return project;
    }

    private ProjectTechnicalPrepareSaveReqVO technicalReq(Long projectId) {
        ProjectTechnicalPrepareSaveReqVO reqVO = new ProjectTechnicalPrepareSaveReqVO();
        reqVO.setPrepareNo("E2E-TECH-001");
        reqVO.setProjectId(projectId);
        reqVO.setDrawingUrl("/e2e/drawing.pdf");
        reqVO.setProcessRequirement("按图纸工艺执行");
        reqVO.setTechnicalRequirement("技术交底完成");
        reqVO.setSafetyRequirement("断电挂牌");
        reqVO.setRemark("E2E 技术准备");
        return reqVO;
    }

    private ProjectProcessTaskDO createTask(Long projectId, int sortNo, String code) {
        ProjectProcessTaskDO task = ProjectProcessTaskDO.builder()
                .projectId(projectId)
                .processCode("E2E-" + code)
                .processName("E2E " + code)
                .sortNo(sortNo)
                .weightPercent(new BigDecimal("50.0000"))
                .status(ProjectProcessStatusEnum.PENDING.getStatus())
                .progressPercent(BigDecimal.ZERO.setScale(4))
                .build();
        projectProcessTaskMapper.insert(task);
        return task;
    }

    private ProjectProcessHandoverReviewDO latestReview(Long previousTaskId, Long nextTaskId) {
        ProjectProcessHandoverReviewDO review = projectProcessHandoverReviewMapper
                .selectLatestByTaskPair(previousTaskId, nextTaskId);
        assertNotNull(review);
        return review;
    }

    private ProjectAcceptanceSaveReqVO initialAcceptanceReq(
            String acceptanceNo, Long projectId, String qualifiedQty, String unqualifiedQty) {
        BigDecimal qualified = new BigDecimal(qualifiedQty);
        BigDecimal unqualified = new BigDecimal(unqualifiedQty);
        ProjectAcceptanceSaveReqVO reqVO = new ProjectAcceptanceSaveReqVO();
        reqVO.setAcceptanceNo(acceptanceNo);
        reqVO.setProjectId(projectId);
        reqVO.setBatchQty(qualified.add(unqualified));
        reqVO.setAcceptanceType(ProjectAcceptanceTypeEnum.INITIAL.getType());
        reqVO.setAcceptanceDate(FLOW_DATE);
        reqVO.setQualifiedQty(qualified);
        reqVO.setUnqualifiedQty(unqualified);
        reqVO.setReworkReason("尺寸不合格");
        reqVO.setReworkRequirement("整改后复验");
        reqVO.setRemark("E2E 分批验收");
        return reqVO;
    }

    private ProjectAcceptanceSaveReqVO reinspectionReq(
            String acceptanceNo, Long projectId, Long sourceAcceptanceId, Long reworkId) {
        ProjectAcceptanceSaveReqVO reqVO = initialAcceptanceReq(
                acceptanceNo, projectId, "10.0000", "0.0000");
        reqVO.setAcceptanceType(ProjectAcceptanceTypeEnum.REINSPECTION.getType());
        reqVO.setSourceAcceptanceId(sourceAcceptanceId);
        reqVO.setReworkId(reworkId);
        return reqVO;
    }

    private ProjectMaterialDO createMaterial() {
        ProjectMaterialDO material = ProjectMaterialDO.builder()
                .materialCode("E2E-FINISHED-PRODUCT")
                .materialName("E2E finished product")
                .unit("set")
                .safeStock(BigDecimal.ZERO.setScale(4))
                .maxStock(new BigDecimal("1000.0000"))
                .currentStock(BigDecimal.ZERO.setScale(4))
                .availableStock(BigDecimal.ZERO.setScale(4))
                .referencePrice(BigDecimal.ONE.setScale(2))
                .status(0)
                .build();
        projectMaterialMapper.insert(material);
        return material;
    }

    private ProjectProductInboundSaveReqVO inboundReq(String inboundNo, Long projectId, Long materialId,
            List<Long> acceptanceIds, List<String> quantities) {
        ProjectProductInboundSaveReqVO reqVO = new ProjectProductInboundSaveReqVO();
        reqVO.setInboundNo(inboundNo);
        reqVO.setProjectId(projectId);
        reqVO.setDeliveryUnit("E2E workshop");
        reqVO.setInboundDate(FLOW_DATE);
        reqVO.setWarehouseCode(WAREHOUSE_CODE);
        reqVO.setWarehouseName("成品仓");
        reqVO.setRemark("E2E 分批入库");
        List<ProjectProductInboundSaveReqVO.Item> items = new ArrayList<>();
        for (int i = 0; i < acceptanceIds.size(); i++) {
            ProjectProductInboundSaveReqVO.Item item = new ProjectProductInboundSaveReqVO.Item();
            item.setAcceptanceRecordId(acceptanceIds.get(i));
            item.setMaterialId(materialId);
            item.setProductName("E2E finished product");
            item.setUnit("set");
            item.setQty(new BigDecimal(quantities.get(i)));
            item.setUnitPrice(BigDecimal.ONE.setScale(2));
            items.add(item);
        }
        reqVO.setItems(items);
        return reqVO;
    }

    private ProjectProductOutboundSaveReqVO outboundReq(Long projectId, Long materialId) {
        ProjectProductOutboundSaveReqVO reqVO = new ProjectProductOutboundSaveReqVO();
        reqVO.setOutboundNo("E2E-OUT-100");
        reqVO.setProjectId(projectId);
        reqVO.setCustomerName("E2E Customer");
        reqVO.setOutboundDate(FLOW_DATE);
        reqVO.setWarehouseCode(WAREHOUSE_CODE);
        reqVO.setWarehouseName("成品仓");
        ProjectProductOutboundSaveReqVO.Item item = new ProjectProductOutboundSaveReqVO.Item();
        item.setMaterialId(materialId);
        item.setProductName("E2E finished product");
        item.setUnit("set");
        item.setQty(new BigDecimal("100.0000"));
        item.setUnitPrice(BigDecimal.ONE.setScale(2));
        reqVO.setItems(Collections.singletonList(item));
        return reqVO;
    }

    private ProjectDeliverySignoffSaveReqVO signoffReq(Long projectId, Long outboundId) {
        ProjectDeliverySignoffSaveReqVO reqVO = new ProjectDeliverySignoffSaveReqVO();
        reqVO.setSignoffNo("E2E-SIGNOFF-001");
        reqVO.setProjectId(projectId);
        reqVO.setOutboundId(outboundId);
        reqVO.setCustomerName("E2E Customer");
        reqVO.setSignoffUser("Customer User");
        reqVO.setSignoffDate(FLOW_DATE);
        reqVO.setWarrantyStartDate(FLOW_DATE);
        reqVO.setWarrantyEndDate(FLOW_DATE.plusYears(1));
        reqVO.setAttachmentUrls(Collections.singletonList("/e2e/signoff.pdf"));
        reqVO.setRemark("客户已签收");
        return reqVO;
    }

    private Long createContract(String contractNo, List<String> attachmentUrls) {
        ProjectContractSaveReqVO reqVO = new ProjectContractSaveReqVO();
        reqVO.setContractNo(contractNo);
        reqVO.setAttachmentUrls(attachmentUrls);
        reqVO.setRemark("E2E contract");
        return projectContractService.createContract(reqVO);
    }

    private void seedFinancialFacts(Long projectId, Long suffix) {
        projectCostLedgerMapper.insert(ProjectCostLedgerDO.builder()
                .projectId(projectId)
                .sourceType("e2e-seed")
                .sourceId(suffix)
                .costType("material")
                .amount(new BigDecimal("200.00"))
                .occurDate(FLOW_DATE)
                .remark("order-owned cost")
                .build());
        projectReceiptRecordMapper.insert(ProjectReceiptRecordDO.builder()
                .receiptNo("E2E-RECEIPT-" + suffix)
                .projectId(projectId)
                .receiptAmount(new BigDecimal("300.00"))
                .receiptDate(FLOW_DATE)
                .payerName("E2E Customer")
                .approvalStatus("approved")
                .remark("order-owned receipt")
                .build());
    }

    private Map<String, Object> financialSnapshot(Long projectId) {
        ProjectBaseDO project = projectBaseMapper.selectById(projectId);
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("status", project.getStatus());
        snapshot.put("contractAmount", project.getContractAmount());
        snapshot.put("receivedAmount", project.getReceivedAmount());
        snapshot.put("totalCostAmount", project.getTotalCostAmount());
        snapshot.put("profitAmount", project.getProfitAmount());
        snapshot.put("profitRate", project.getProfitRate());
        snapshot.put("costRows", projectCostLedgerMapper.selectListByProjectId(projectId).stream()
                .map(row -> row.getId() + ":" + row.getSourceType() + ":" + row.getSourceId() + ":"
                        + row.getCostType() + ":" + row.getAmount())
                .collect(Collectors.toList()));
        snapshot.put("receiptRows", projectReceiptRecordMapper.selectListByProjectId(projectId).stream()
                .map(row -> row.getId() + ":" + row.getReceiptNo() + ":" + row.getReceiptAmount() + ":"
                        + row.getApprovalStatus())
                .collect(Collectors.toList()));
        return snapshot;
    }

    private void assertContractIsolation(Long sourceContractId, Long targetContractId,
            Long primaryProjectId, Long secondaryProjectId) {
        ProjectContractDO source = projectContractMapper.selectById(sourceContractId);
        ProjectContractDO target = projectContractMapper.selectById(targetContractId);
        assertEquals(ProjectContractStatusEnum.ACTIVE.getStatus(), source.getStatus());
        assertEquals(ProjectContractStatusEnum.ACTIVE.getStatus(), target.getStatus());
        assertEquals(Arrays.asList("/e2e/a.pdf", "/e2e/b.pdf"), source.getAttachmentUrls());
        assertEquals(targetContractId, projectBaseMapper.selectById(primaryProjectId).getContractId());
        assertEquals(sourceContractId, projectBaseMapper.selectById(secondaryProjectId).getContractId());

        List<ProjectOperationLogDO> primaryContractLogs = operationLogs(primaryProjectId).stream()
                .filter(log -> Arrays.asList("contract_bind", "contract_transfer").contains(log.getActionType()))
                .collect(Collectors.toList());
        assertEquals(Arrays.asList("contract_bind", "contract_transfer"), primaryContractLogs.stream()
                .map(ProjectOperationLogDO::getActionType).collect(Collectors.toList()));
        assertEquals("客户合同主体调整", primaryContractLogs.get(1).getReason());
        assertTrue(primaryContractLogs.stream().allMatch(log ->
                Collections.singleton("contractId").equals(log.getBeforeSnapshot().keySet())
                        && Collections.singleton("contractId").equals(log.getAfterSnapshot().keySet())));

        Integer financialColumns = new JdbcTemplate(dataSource).queryForObject(
                "SELECT COUNT(*) FROM information_schema.columns "
                        + "WHERE table_schema = DATABASE() AND table_name = 'project_contract' "
                        + "AND column_name IN ('contract_amount', 'cost_amount', 'revenue_amount', "
                        + "'received_amount', 'payment_amount', 'profit_amount', 'profit_rate')",
                Integer.class);
        assertEquals(0, financialColumns);
        Set<String> contractFields = Arrays.stream(ProjectContractDO.class.getDeclaredFields())
                .map(field -> field.getName()).collect(Collectors.toSet());
        assertTrue(Collections.disjoint(contractFields, Arrays.asList(
                "contractAmount", "costAmount", "revenueAmount", "receivedAmount",
                "paymentAmount", "profitAmount", "profitRate")));
    }

    private void assertLifecycleLogs(Long projectId) {
        List<String> actionTypes = operationLogs(projectId).stream()
                .map(ProjectOperationLogDO::getActionType).collect(Collectors.toList());
        assertTrue(actionTypes.containsAll(Arrays.asList(
                "technical_prepare", "technical_confirm", "pending_dispatch", "dispatch",
                "start_production", "production_finished", "acceptance_fulfillment_reconcile",
                "product_inbound_reconcile", "product_outbound_reconcile", "delivery_signoff",
                "contract_bind", "contract_transfer")), actionTypes.toString());
    }

    private List<ProjectOperationLogDO> operationLogs(Long projectId) {
        return projectOperationLogMapper.selectList(new LambdaQueryWrapper<ProjectOperationLogDO>()
                .eq(ProjectOperationLogDO::getProjectId, projectId)
                .orderByAsc(ProjectOperationLogDO::getId));
    }

    private List<ProjectAcceptanceRecordDO> acceptanceRecords(Long projectId) {
        return projectAcceptanceRecordMapper.selectList(new LambdaQueryWrapper<ProjectAcceptanceRecordDO>()
                .eq(ProjectAcceptanceRecordDO::getProjectId, projectId));
    }

    private List<ProjectReworkRecordDO> reworkRecords(Long projectId) {
        return projectReworkRecordMapper.selectList(new LambdaQueryWrapper<ProjectReworkRecordDO>()
                .eq(ProjectReworkRecordDO::getProjectId, projectId));
    }

    private List<ProjectProductInboundDO> inboundDocuments(Long projectId) {
        return projectProductInboundMapper.selectList(new LambdaQueryWrapper<ProjectProductInboundDO>()
                .eq(ProjectProductInboundDO::getProjectId, projectId));
    }

    private List<ProjectProductOutboundDO> outboundDocuments(Long projectId) {
        return projectProductOutboundMapper.selectList(new LambdaQueryWrapper<ProjectProductOutboundDO>()
                .eq(ProjectProductOutboundDO::getProjectId, projectId));
    }

    private void assertStock(Long projectId, Long materialId, String expectedQty) {
        ProjectStockBalanceDO balance = projectStockBalanceMapper.selectOne(
                new LambdaQueryWrapper<ProjectStockBalanceDO>()
                        .eq(ProjectStockBalanceDO::getProjectId, projectId)
                        .eq(ProjectStockBalanceDO::getMaterialId, materialId)
                        .eq(ProjectStockBalanceDO::getWarehouseCode, WAREHOUSE_CODE));
        assertNotNull(balance);
        assertBigDecimal(expectedQty, balance.getCurrentQty());
        assertBigDecimal(expectedQty, balance.getAvailableQty());
    }

    private void assertStockLedger(Long projectId) {
        List<ProjectStockLedgerDO> ledgers = projectStockLedgerMapper.selectListByProjectId(projectId);
        assertEquals(4, ledgers.size());
        assertEquals(4L, ledgers.stream().map(ProjectStockLedgerDO::getIdempotencyKey).distinct().count());
        assertBigDecimal("100.0000", ledgers.stream()
                .filter(row -> row.getChangeQty().compareTo(BigDecimal.ZERO) > 0)
                .map(ProjectStockLedgerDO::getChangeQty).reduce(BigDecimal.ZERO, BigDecimal::add));
        assertBigDecimal("-100.0000", ledgers.stream()
                .filter(row -> row.getChangeQty().compareTo(BigDecimal.ZERO) < 0)
                .map(ProjectStockLedgerDO::getChangeQty).reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    private void assertProjectStatus(Long projectId, ProjectMainStatusEnum expected) {
        assertEquals(expected.getStatus(), projectBaseMapper.selectById(projectId).getStatus());
    }

    private void assertBigDecimal(String expected, BigDecimal actual) {
        assertNotNull(actual);
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

}
