package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.bpm.api.task.BpmProcessInstanceApi;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockLedgerDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectStockLedgerMapper;
import cn.iocoder.yudao.module.project.enums.ProjectApprovalStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationProcessConfigService;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.plan.ProjectPlanApprovalGateService;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

@Import(ProjectMaterialRequisitionServiceImpl.class)
class ProjectMaterialRequisitionMySqlIT extends BaseDbUnitTest {

    private static final String LEDGER_TAIL_FAILURE = "material-requisition-ledger-tail-failure";
    private static final BigDecimal INITIAL_STOCK = new BigDecimal("10.0000");
    private static final BigDecimal REQUISITION_QTY = new BigDecimal("3.0000");

    @Resource
    private ProjectMaterialRequisitionService projectMaterialRequisitionService;
    @Resource
    private ProjectMaterialMapper projectMaterialMapper;
    @Resource
    private ProjectMaterialRequisitionMapper projectMaterialRequisitionMapper;
    @Resource
    private ProjectMaterialRequisitionItemMapper projectMaterialRequisitionItemMapper;
    @Resource
    private SqlSessionFactory sqlSessionFactory;

    @SpyBean
    private ProjectStockLedgerMapper projectStockLedgerMapper;

    @MockBean
    private BpmProcessInstanceApi processInstanceApi;
    @MockBean
    private ProjectApplicationProcessConfigService projectApplicationProcessConfigService;
    @MockBean
    private ProjectCustomIndexService projectCustomIndexService;
    @MockBean
    private ProjectPlanApprovalGateService projectPlanApprovalGateService;
    @MockBean
    private ProjectOperationLogService projectOperationLogService;

    @Test
    void testApproveRollsBackStatusStockAndLedgerWhenLedgerTailFails() {
        RequisitionFixture fixture = createProcessingRequisition("rollback");
        ProjectStockLedgerMapper realStockLedgerMapper =
                new SqlSessionTemplate(sqlSessionFactory).getMapper(ProjectStockLedgerMapper.class);
        doAnswer(invocation -> {
            if (!TransactionSynchronizationManager.isActualTransactionActive()) {
                throw new AssertionError("stock ledger insert must run in a Spring transaction");
            }
            ProjectStockLedgerDO ledger = invocation.getArgument(0, ProjectStockLedgerDO.class);
            int insertedRows = realStockLedgerMapper.insert(ledger);
            if (insertedRows != 1) {
                throw new AssertionError("expected one real stock ledger insert, actual=" + insertedRows);
            }
            throw new IllegalStateException(LEDGER_TAIL_FAILURE);
        }).when(projectStockLedgerMapper).insert((ProjectStockLedgerDO) any(ProjectStockLedgerDO.class));

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> projectMaterialRequisitionService.approveMaterialRequisition(fixture.requisition.getId()));

        assertEquals(LEDGER_TAIL_FAILURE, failure.getMessage());
        ProjectMaterialRequisitionDO requisitionAfter =
                projectMaterialRequisitionMapper.selectById(fixture.requisition.getId());
        assertEquals(ProjectApprovalStatusEnum.PROCESSING.getStatus(), requisitionAfter.getApprovalStatus());
        ProjectMaterialDO materialAfter = projectMaterialMapper.selectById(fixture.material.getId());
        assertBigDecimal(INITIAL_STOCK, materialAfter.getCurrentStock());
        assertBigDecimal(INITIAL_STOCK, materialAfter.getAvailableStock());
        assertTrue(projectStockLedgerMapper.selectListByBiz(
                ProjectBizTypeConstants.MATERIAL_REQUISITION, fixture.requisition.getId()).isEmpty());
    }

    @Test
    void testConcurrentDuplicateApproveDeductsAndWritesLedgerOnce() throws Exception {
        RequisitionFixture fixture = createProcessingRequisition("concurrent");

        List<Throwable> outcomes = runConcurrently(
                () -> projectMaterialRequisitionService.approveMaterialRequisition(fixture.requisition.getId()),
                () -> projectMaterialRequisitionService.approveMaterialRequisition(fixture.requisition.getId()));

        assertEquals(2L, outcomes.stream().filter(Objects::isNull).count(),
                "duplicate approval should complete idempotently: " + outcomes);
        ProjectMaterialRequisitionDO requisitionAfter =
                projectMaterialRequisitionMapper.selectById(fixture.requisition.getId());
        assertEquals(ProjectApprovalStatusEnum.CONFIRMED.getStatus(), requisitionAfter.getApprovalStatus());
        ProjectMaterialDO materialAfter = projectMaterialMapper.selectById(fixture.material.getId());
        assertBigDecimal(new BigDecimal("7.0000"), materialAfter.getCurrentStock());
        assertBigDecimal(new BigDecimal("7.0000"), materialAfter.getAvailableStock());
        List<ProjectStockLedgerDO> ledgers = projectStockLedgerMapper.selectListByBiz(
                ProjectBizTypeConstants.MATERIAL_REQUISITION, fixture.requisition.getId());
        assertEquals(1, ledgers.size());
        ProjectStockLedgerDO ledger = ledgers.get(0);
        assertEquals(fixture.material.getId(), ledger.getMaterialId());
        assertEquals("out", ledger.getDirection());
        assertBigDecimal(REQUISITION_QTY.negate(), ledger.getChangeQty());
        assertBigDecimal(INITIAL_STOCK, ledger.getBeforeQty());
        assertBigDecimal(new BigDecimal("7.0000"), ledger.getAfterQty());
    }

    private RequisitionFixture createProcessingRequisition(String scenario) {
        String suffix = scenario + "-" + UUID.randomUUID().toString().replace("-", "");
        ProjectMaterialDO material = ProjectMaterialDO.builder()
                .materialCode("REQUISITION-IT-" + suffix)
                .materialName("Requisition integration material")
                .unit("piece")
                .safeStock(BigDecimal.ZERO.setScale(4))
                .maxStock(new BigDecimal("100.0000"))
                .currentStock(INITIAL_STOCK)
                .availableStock(INITIAL_STOCK)
                .referencePrice(new BigDecimal("2.00"))
                .status(0)
                .build();
        assertEquals(1, projectMaterialMapper.insert(material));
        assertNotNull(material.getId());

        ProjectMaterialRequisitionDO requisition = ProjectMaterialRequisitionDO.builder()
                .requisitionNo("REQUISITION-IT-" + suffix)
                .projectId(910001L)
                .applicantUserId(30L)
                .applicantDeptId(40L)
                .reason("real MySQL integration verification")
                .processInstanceId("process-" + suffix)
                .approvalStatus(ProjectApprovalStatusEnum.PROCESSING.getStatus())
                .versionNo(1)
                .latestFlag(true)
                .build();
        assertEquals(1, projectMaterialRequisitionMapper.insert(requisition));
        assertNotNull(requisition.getId());

        ProjectMaterialRequisitionItemDO item = ProjectMaterialRequisitionItemDO.builder()
                .requisitionId(requisition.getId())
                .materialId(material.getId())
                .qty(REQUISITION_QTY)
                .unitPrice(new BigDecimal("2.00"))
                .amount(new BigDecimal("6.00"))
                .remark("integration evidence")
                .build();
        assertEquals(1, projectMaterialRequisitionItemMapper.insert(item));
        assertNotNull(item.getId());
        return new RequisitionFixture(material, requisition);
    }

    private List<Throwable> runConcurrently(Runnable first, Runnable second) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Throwable> firstFuture = executor.submit(() -> runAfterBarrier(first, ready, start));
            Future<Throwable> secondFuture = executor.submit(() -> runAfterBarrier(second, ready, start));
            assertTrue(ready.await(10, TimeUnit.SECONDS), "workers did not become ready");
            start.countDown();
            return Arrays.asList(firstFuture.get(30, TimeUnit.SECONDS),
                    secondFuture.get(30, TimeUnit.SECONDS));
        } finally {
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    private Throwable runAfterBarrier(Runnable action, CountDownLatch ready, CountDownLatch start) {
        ready.countDown();
        try {
            if (!start.await(10, TimeUnit.SECONDS)) {
                return new AssertionError("concurrent start timed out");
            }
            action.run();
            return null;
        } catch (Throwable throwable) {
            return throwable;
        }
    }

    private void assertBigDecimal(BigDecimal expected, BigDecimal actual) {
        assertNotNull(actual);
        assertEquals(0, expected.compareTo(actual));
    }

    private static final class RequisitionFixture {
        private final ProjectMaterialDO material;
        private final ProjectMaterialRequisitionDO requisition;

        private RequisitionFixture(ProjectMaterialDO material, ProjectMaterialRequisitionDO requisition) {
            this.material = material;
            this.requisition = requisition;
        }
    }

}
