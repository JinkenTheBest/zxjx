package cn.iocoder.yudao.module.project.service.quality;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectBaseSaveReqVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptanceSaveReqVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectReworkFinishReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceRecordDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectReworkRecordDO;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceRecordMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectReworkRecordMapper;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceProgressEnum;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceResultEnum;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceTypeEnum;
import cn.iocoder.yudao.module.project.enums.ProjectMainStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectProcessStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectReworkStatusEnum;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostLedgerService;
import cn.iocoder.yudao.module.project.service.lifecycle.ProjectLifecycleService;
import cn.iocoder.yudao.module.project.service.material.ProjectFulfillmentProgressServiceImpl;
import cn.iocoder.yudao.module.project.service.project.ProjectBaseService;
import cn.iocoder.yudao.module.project.service.project.ProjectBaseServiceImpl;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ACCEPTANCE_BATCH_QUANTITY_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ACCEPTANCE_BATCH_QUANTITY_OVERFLOW;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ACCEPTANCE_FINAL_PROCESS_NOT_READY;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ACCEPTANCE_RECORD_NO_DUPLICATE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_PRODUCT_QUANTITY_CHANGE_FORBIDDEN;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.REWORK_RECORD_NO_DUPLICATE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.REWORK_STATUS_INVALID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.clearInvocations;

@Import({ProjectAcceptanceServiceImpl.class, ProjectAcceptanceProgressServiceImpl.class,
        ProjectFulfillmentProgressServiceImpl.class,
        ProjectReworkServiceImpl.class, ProjectBaseServiceImpl.class})
class ProjectAcceptanceBatchMySqlIT extends BaseDbUnitTest {

    private static final Long TEST_OPERATOR_USER_ID = 30L;

    @Resource
    private ProjectAcceptanceService projectAcceptanceService;
    @Resource
    private ProjectReworkService projectReworkService;
    @Resource
    private ProjectBaseService projectBaseService;
    @Resource
    private ProjectAcceptanceRecordMapper projectAcceptanceRecordMapper;
    @Resource
    private ProjectReworkRecordMapper projectReworkRecordMapper;
    @Resource
    private ProjectProcessTaskMapper projectProcessTaskMapper;
    @Resource
    private ProjectBaseMapper projectBaseMapper;
    @Resource
    private PlatformTransactionManager transactionManager;

    @MockBean
    private ProjectCustomIndexService projectCustomIndexService;
    @MockBean
    private ProjectCostLedgerService projectCostLedgerService;
    @MockBean
    private ProjectLifecycleService projectLifecycleService;

    @BeforeEach
    void setUp() {
        clearInvocations(projectCustomIndexService, projectCostLedgerService, projectLifecycleService);
    }

    @Test
    void testInitialBatchesUseAggregateCapacityAndDeterministicFinalTask() {
        ProjectBaseDO project = createProject("initial", "100.0000");
        createFinishedTask(project.getId(), 1, "first");
        createFinishedTask(project.getId(), 5, "same-sort-low-id");
        ProjectProcessTaskDO authoritativeFinal =
                createFinishedTask(project.getId(), 5, "same-sort-high-id");

        Long firstId = projectAcceptanceService.createAcceptance(
                30L, initialReq("ACC-IT-INITIAL-40", project.getId(), "40.0000", "0.0000"));
        ProjectAcceptanceRecordDO first = projectAcceptanceRecordMapper.selectById(firstId);
        assertEquals(authoritativeFinal.getId(), first.getProcessTaskId());
        assertEquals(ProjectAcceptanceResultEnum.QUALIFIED.getResult(), first.getResult());
        assertEquals(ProjectAcceptanceStatusEnum.QUALIFIED.getStatus(), first.getStatus());
        assertBigDecimal("40.0000", first.getBatchQty());
        assertEquals(ProjectAcceptanceProgressEnum.PARTIAL.getProgress(),
                projectBaseMapper.selectById(project.getId()).getAcceptanceStatus());

        ProjectAcceptanceRecordDO voided = ProjectAcceptanceRecordDO.builder()
                .acceptanceNo("ACC-IT-VOIDED")
                .projectId(project.getId())
                .processTaskId(authoritativeFinal.getId())
                .acceptanceType(ProjectAcceptanceTypeEnum.INITIAL.getType())
                .status(ProjectAcceptanceStatusEnum.VOIDED.getStatus())
                .result(ProjectAcceptanceResultEnum.QUALIFIED.getResult())
                .acceptanceDate(LocalDate.of(2026, 7, 13))
                .inspectorUserId(30L)
                .batchQty(new BigDecimal("999.0000"))
                .qualifiedQty(new BigDecimal("999.0000"))
                .unqualifiedQty(new BigDecimal("0.0000"))
                .build();
        projectAcceptanceRecordMapper.insert(voided);
        assertBigDecimal("40.0000",
                projectAcceptanceRecordMapper.sumEffectiveInitialBatchQtyByProjectId(project.getId()));
        assertBigDecimal("40.0000",
                projectAcceptanceRecordMapper.sumEffectiveQualifiedQtyByProjectId(project.getId()));

        assertServiceCode(ACCEPTANCE_BATCH_QUANTITY_OVERFLOW,
                () -> projectAcceptanceService.createAcceptance(
                        30L, initialReq("ACC-IT-INITIAL-61", project.getId(), "61.0000", "0.0000")));
        assertNull(projectAcceptanceRecordMapper.selectByAcceptanceNo("ACC-IT-INITIAL-61"));

        Long secondId = projectAcceptanceService.createAcceptance(
                31L, initialReq("ACC-IT-INITIAL-60", project.getId(), "60.0000", "0.0000"));
        ProjectAcceptanceRecordDO second = projectAcceptanceRecordMapper.selectById(secondId);
        assertEquals(authoritativeFinal.getId(), second.getProcessTaskId());
        assertBigDecimal("100.0000",
                projectAcceptanceRecordMapper.sumEffectiveInitialBatchQtyByProjectId(project.getId()));
        assertBigDecimal("100.0000",
                projectAcceptanceRecordMapper.sumEffectiveQualifiedQtyByProjectId(project.getId()));

        ProjectBaseDO storedProject = projectBaseMapper.selectById(project.getId());
        assertEquals(ProjectAcceptanceProgressEnum.COMPLETED.getProgress(), storedProject.getAcceptanceStatus());
        assertEquals(ProjectMainStatusEnum.PENDING_ACCEPTANCE.getStatus(), storedProject.getStatus());
        assertEquals(2, effectiveAcceptanceRecords(project.getId()).size());
    }

    @Test
    void testSubScaleQuantityRejectedBeforeDatabaseRounding() {
        ProjectBaseDO project = createProject("sub-scale", "1.0000");
        createFinishedTask(project.getId(), 1, "final");

        assertServiceCode(ACCEPTANCE_BATCH_QUANTITY_INVALID,
                () -> projectAcceptanceService.createAcceptance(
                        30L, initialReq("ACC-IT-SUB-SCALE", project.getId(), "0.00001", "0")));

        assertTrue(acceptanceRecords(project.getId()).isEmpty());
        ProjectBaseDO stored = projectBaseMapper.selectById(project.getId());
        assertEquals(ProjectAcceptanceProgressEnum.PENDING.getProgress(), stored.getAcceptanceStatus());
        assertEquals(ProjectMainStatusEnum.PENDING_ACCEPTANCE.getStatus(), stored.getStatus());
    }

    @Test
    void testMixedBatchTwoRoundReinspectionCreditsRootExactlyOnce() {
        ProjectBaseDO project = createProject("two-round", "50.0000");
        ProjectProcessTaskDO finalTask = createFinishedTask(project.getId(), 9, "final");

        Long initialId = projectAcceptanceService.createAcceptance(
                30L, initialReq("ACC-IT-MIXED", project.getId(), "40.0000", "10.0000"));
        ProjectAcceptanceRecordDO initial = projectAcceptanceRecordMapper.selectById(initialId);
        assertEquals(ProjectAcceptanceResultEnum.MIXED.getResult(), initial.getResult());
        assertEquals(ProjectAcceptanceStatusEnum.MIXED.getStatus(), initial.getStatus());
        assertEquals(finalTask.getId(), initial.getProcessTaskId());
        ProjectReworkRecordDO roundOne = reworkByAcceptance(initialId);
        assertNotNull(roundOne);
        assertEquals(1, roundOne.getRoundNo());
        assertEquals(ProjectReworkStatusEnum.PENDING_RECTIFICATION.getStatus(), roundOne.getStatus());
        assertEquals("RW-" + initialId + "-1", roundOne.getReworkNo());

        projectReworkService.finishRework(roundOne.getId(), TEST_OPERATOR_USER_ID, finishReq());
        assertEquals(ProjectReworkStatusEnum.PENDING_RECHECK.getStatus(),
                projectReworkRecordMapper.selectById(roundOne.getId()).getStatus());

        Long firstReinspectionId = projectAcceptanceService.createAcceptance(31L,
                reinspectionReq("ACC-IT-RECHECK-1", project.getId(), "5.0000", "5.0000",
                        initialId, roundOne.getId()));
        ProjectAcceptanceRecordDO firstReinspection =
                projectAcceptanceRecordMapper.selectById(firstReinspectionId);
        assertEquals(initialId, firstReinspection.getSourceAcceptanceId());
        assertEquals(roundOne.getId(), firstReinspection.getReworkId());
        assertEquals(finalTask.getId(), firstReinspection.getProcessTaskId());
        ProjectReworkRecordDO storedRoundOne = projectReworkRecordMapper.selectById(roundOne.getId());
        assertEquals(ProjectReworkStatusEnum.RECHECK_UNQUALIFIED.getStatus(), storedRoundOne.getStatus());
        assertEquals(firstReinspectionId, storedRoundOne.getVerifyAcceptanceId());

        ProjectReworkRecordDO roundTwo = reworkByAcceptance(firstReinspectionId);
        assertNotNull(roundTwo);
        assertEquals(2, roundTwo.getRoundNo());
        assertEquals(ProjectReworkStatusEnum.PENDING_RECTIFICATION.getStatus(), roundTwo.getStatus());
        assertEquals("RW-" + firstReinspectionId + "-2", roundTwo.getReworkNo());
        projectReworkService.finishRework(roundTwo.getId(), TEST_OPERATOR_USER_ID, finishReq());

        Long secondReinspectionId = projectAcceptanceService.createAcceptance(32L,
                reinspectionReq("ACC-IT-RECHECK-2", project.getId(), "5.0000", "0.0000",
                        firstReinspectionId, roundTwo.getId()));
        ProjectAcceptanceRecordDO secondReinspection =
                projectAcceptanceRecordMapper.selectById(secondReinspectionId);
        assertEquals(firstReinspectionId, secondReinspection.getSourceAcceptanceId());
        assertEquals(roundTwo.getId(), secondReinspection.getReworkId());
        ProjectReworkRecordDO storedRoundTwo = projectReworkRecordMapper.selectById(roundTwo.getId());
        assertEquals(ProjectReworkStatusEnum.RECHECK_QUALIFIED.getStatus(), storedRoundTwo.getStatus());
        assertEquals(secondReinspectionId, storedRoundTwo.getVerifyAcceptanceId());

        assertBigDecimal("50.0000",
                projectAcceptanceRecordMapper.sumEffectiveInitialBatchQtyByProjectId(project.getId()));
        assertBigDecimal("50.0000",
                projectAcceptanceRecordMapper.sumEffectiveQualifiedQtyByProjectId(project.getId()));
        assertEquals(3, acceptanceRecords(project.getId()).size());
        assertEquals(2, reworkRecords(project.getId()).size());
        ProjectBaseDO storedProject = projectBaseMapper.selectById(project.getId());
        assertEquals(ProjectAcceptanceProgressEnum.COMPLETED.getProgress(), storedProject.getAcceptanceStatus());
        assertEquals(ProjectMainStatusEnum.PENDING_ACCEPTANCE.getStatus(), storedProject.getStatus());
    }

    @Test
    void testConcurrentReinspectionOfSameRoundCreatesOneCreditAndOneNextRound() throws Exception {
        ProjectBaseDO project = createProject("concurrent-recheck", "10.0000");
        createFinishedTask(project.getId(), 1, "final");
        Long initialId = projectAcceptanceService.createAcceptance(
                30L, initialReq("ACC-IT-CONCURRENT-ROOT", project.getId(), "0.0000", "10.0000"));
        ProjectReworkRecordDO roundOne = reworkByAcceptance(initialId);
        projectReworkService.finishRework(roundOne.getId(), TEST_OPERATOR_USER_ID, finishReq());

        List<Throwable> outcomes = runConcurrently(
                () -> projectAcceptanceService.createAcceptance(31L,
                        reinspectionReq("ACC-IT-CONCURRENT-A", project.getId(), "5.0000", "0.0000",
                                initialId, roundOne.getId())),
                () -> projectAcceptanceService.createAcceptance(32L,
                        reinspectionReq("ACC-IT-CONCURRENT-B", project.getId(), "5.0000", "0.0000",
                                initialId, roundOne.getId())));

        assertEquals(1L, outcomes.stream().filter(outcome -> outcome == null).count());
        Throwable failure = outcomes.stream().filter(outcome -> outcome != null).findFirst().orElse(null);
        assertNotNull(failure);
        assertServiceCode(REWORK_STATUS_INVALID, failure);
        List<ProjectAcceptanceRecordDO> records = acceptanceRecords(project.getId());
        assertEquals(2, records.size());
        assertEquals(1L, records.stream()
                .filter(record -> ProjectAcceptanceTypeEnum.REINSPECTION.getType()
                        .equals(record.getAcceptanceType()))
                .count());
        assertBigDecimal("5.0000",
                projectAcceptanceRecordMapper.sumEffectiveQualifiedQtyByProjectId(project.getId()));
        List<ProjectReworkRecordDO> reworks = reworkRecords(project.getId());
        assertEquals(2, reworks.size());
        assertEquals(1L, reworks.stream()
                .filter(rework -> ProjectReworkStatusEnum.PENDING_RECHECK.getStatus().equals(rework.getStatus()))
                .count());
        assertEquals(ProjectAcceptanceProgressEnum.PARTIAL.getProgress(),
                projectBaseMapper.selectById(project.getId()).getAcceptanceStatus());
    }

    @Test
    void testConcurrentCrossProjectUniqueNumbersReturnDomainErrors() throws Exception {
        ProjectBaseDO acceptanceProjectA = createProject("duplicate-acceptance-a", "1.0000");
        ProjectBaseDO acceptanceProjectB = createProject("duplicate-acceptance-b", "1.0000");
        createFinishedTask(acceptanceProjectA.getId(), 1, "acceptance-a-final");
        createFinishedTask(acceptanceProjectB.getId(), 1, "acceptance-b-final");

        List<Throwable> acceptanceOutcomes = runConcurrently(
                () -> projectAcceptanceService.createAcceptance(30L,
                        initialReq("ACC-IT-DUPLICATE", acceptanceProjectA.getId(), "1.0000", "0.0000")),
                () -> projectAcceptanceService.createAcceptance(31L,
                        initialReq("ACC-IT-DUPLICATE", acceptanceProjectB.getId(), "1.0000", "0.0000")));

        assertEquals(1L, acceptanceOutcomes.stream().filter(outcome -> outcome == null).count());
        Throwable acceptanceFailure = acceptanceOutcomes.stream()
                .filter(outcome -> outcome != null).findFirst().orElse(null);
        assertNotNull(acceptanceFailure);
        assertServiceCode(ACCEPTANCE_RECORD_NO_DUPLICATE, acceptanceFailure);
        assertNotNull(projectAcceptanceRecordMapper.selectByAcceptanceNo("ACC-IT-DUPLICATE"));

        ProjectBaseDO reworkProjectA = createProject("duplicate-rework-a", "1.0000");
        ProjectBaseDO reworkProjectB = createProject("duplicate-rework-b", "1.0000");
        createFinishedTask(reworkProjectA.getId(), 1, "rework-a-final");
        createFinishedTask(reworkProjectB.getId(), 1, "rework-b-final");
        ProjectAcceptanceSaveReqVO reworkReqA =
                initialReq("ACC-IT-DUP-REWORK-A", reworkProjectA.getId(), "0.0000", "1.0000");
        ProjectAcceptanceSaveReqVO reworkReqB =
                initialReq("ACC-IT-DUP-REWORK-B", reworkProjectB.getId(), "0.0000", "1.0000");
        reworkReqA.setReworkNo("RW-IT-DUPLICATE");
        reworkReqB.setReworkNo("RW-IT-DUPLICATE");

        List<Throwable> reworkOutcomes = runConcurrently(
                () -> projectAcceptanceService.createAcceptance(32L, reworkReqA),
                () -> projectAcceptanceService.createAcceptance(33L, reworkReqB));

        assertEquals(1L, reworkOutcomes.stream().filter(outcome -> outcome == null).count());
        Throwable reworkFailure = reworkOutcomes.stream()
                .filter(outcome -> outcome != null).findFirst().orElse(null);
        assertNotNull(reworkFailure);
        assertServiceCode(REWORK_RECORD_NO_DUPLICATE, reworkFailure);
        assertNotNull(projectReworkRecordMapper.selectByReworkNo("RW-IT-DUPLICATE"));
        int persistedRootAcceptances = acceptanceRecords(reworkProjectA.getId()).size()
                + acceptanceRecords(reworkProjectB.getId()).size();
        assertEquals(1, persistedRootAcceptances);
    }

    @Test
    void testFirstAcceptanceAndProductQuantityUpdateSerializeInBothOrders() throws Exception {
        ProjectBaseDO acceptanceFirst = createProject("acceptance-first", "100.0000");
        createFinishedTask(acceptanceFirst.getId(), 1, "final");
        List<Throwable> acceptanceFirstOutcomes = runWithFirstProjectLock(
                acceptanceFirst.getId(),
                () -> projectAcceptanceService.createAcceptance(30L,
                        initialReq("ACC-IT-RACE-FIRST", acceptanceFirst.getId(), "40.0000", "0.0000")),
                () -> projectBaseService.updateProject(
                        projectUpdateReq(acceptanceFirst, "120.0000")));

        assertNull(acceptanceFirstOutcomes.get(0));
        assertServiceCode(PROJECT_PRODUCT_QUANTITY_CHANGE_FORBIDDEN, acceptanceFirstOutcomes.get(1));
        assertBigDecimal("100.0000", projectBaseMapper.selectById(acceptanceFirst.getId()).getProductQty());
        assertEquals(1, acceptanceRecords(acceptanceFirst.getId()).size());

        ProjectBaseDO updateFirst = createProject("update-first", "100.0000");
        createFinishedTask(updateFirst.getId(), 1, "final");
        List<Throwable> updateFirstOutcomes = runWithFirstProjectLock(
                updateFirst.getId(),
                () -> projectBaseService.updateProject(projectUpdateReq(updateFirst, "120.0000")),
                () -> projectAcceptanceService.createAcceptance(31L,
                        initialReq("ACC-IT-RACE-SECOND", updateFirst.getId(), "100.0000", "0.0000")));

        assertServiceCode(PROJECT_PRODUCT_QUANTITY_CHANGE_FORBIDDEN, updateFirstOutcomes.get(0));
        assertNull(updateFirstOutcomes.get(1));
        assertBigDecimal("100.0000", projectBaseMapper.selectById(updateFirst.getId()).getProductQty());
        ProjectAcceptanceRecordDO stored =
                projectAcceptanceRecordMapper.selectByAcceptanceNo("ACC-IT-RACE-SECOND");
        assertNotNull(stored);
        assertBigDecimal("100.0000", stored.getBatchQty());
        assertEquals(ProjectAcceptanceProgressEnum.COMPLETED.getProgress(),
                projectBaseMapper.selectById(updateFirst.getId()).getAcceptanceStatus());
    }

    @Test
    void testLockedFinalTaskFailsFastWithoutAcceptanceSideEffects() throws Exception {
        ProjectBaseDO project = createProject("locked-final", "10.0000");
        ProjectProcessTaskDO finalTask = createFinishedTask(project.getId(), 1, "final");
        ExecutorService executor = Executors.newSingleThreadExecutor();
        CountDownLatch taskLocked = new CountDownLatch(1);
        CountDownLatch releaseTask = new CountDownLatch(1);
        Future<?> lockHolder = executor.submit(() -> new TransactionTemplate(transactionManager).execute(status -> {
            assertNotNull(projectProcessTaskMapper.selectByIdForUpdate(finalTask.getId()));
            taskLocked.countDown();
            awaitLatch(releaseTask, "final task release");
            return null;
        }));
        try {
            assertTrue(taskLocked.await(10, TimeUnit.SECONDS));
            assertServiceCode(ACCEPTANCE_FINAL_PROCESS_NOT_READY,
                    () -> projectAcceptanceService.createAcceptance(
                            30L, initialReq("ACC-IT-LOCKED-FINAL", project.getId(), "10.0000", "0.0000")));
        } finally {
            releaseTask.countDown();
            lockHolder.get(20, TimeUnit.SECONDS);
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }

        assertTrue(acceptanceRecords(project.getId()).isEmpty());
        assertTrue(reworkRecords(project.getId()).isEmpty());
        ProjectBaseDO stored = projectBaseMapper.selectById(project.getId());
        assertEquals(ProjectAcceptanceProgressEnum.PENDING.getProgress(), stored.getAcceptanceStatus());
        assertEquals(ProjectMainStatusEnum.PENDING_ACCEPTANCE.getStatus(), stored.getStatus());
    }

    private ProjectBaseDO createProject(String suffix, String productQty) {
        ProjectBaseDO project = ProjectBaseDO.builder()
                .projectCode("ACCEPTANCE-IT-" + suffix)
                .projectName("Acceptance IT " + suffix)
                .productQty(new BigDecimal(productQty))
                .ownerUserId(40L)
                .ownerDeptId(20L)
                .status(ProjectMainStatusEnum.PENDING_ACCEPTANCE.getStatus())
                .acceptanceStatus(ProjectAcceptanceProgressEnum.PENDING.getProgress())
                .build();
        projectBaseMapper.insert(project);
        return project;
    }

    private ProjectProcessTaskDO createFinishedTask(Long projectId, int sortNo, String suffix) {
        ProjectProcessTaskDO task = ProjectProcessTaskDO.builder()
                .projectId(projectId)
                .processCode("ACCEPTANCE-IT-" + suffix)
                .processName("Acceptance IT " + suffix)
                .sortNo(sortNo)
                .weightPercent(new BigDecimal("100.0000"))
                .ownerDeptId(20L)
                .ownerUserId(30L)
                .status(ProjectProcessStatusEnum.FINISHED.getStatus())
                .progressPercent(new BigDecimal("100.0000"))
                .finishTime(LocalDateTime.of(2026, 7, 13, 12, 0))
                .build();
        projectProcessTaskMapper.insert(task);
        return task;
    }

    private ProjectAcceptanceSaveReqVO initialReq(
            String acceptanceNo, Long projectId, String qualifiedQty, String unqualifiedQty) {
        return acceptanceReq(acceptanceNo, projectId, qualifiedQty, unqualifiedQty,
                ProjectAcceptanceTypeEnum.INITIAL.getType(), null, null);
    }

    private ProjectAcceptanceSaveReqVO reinspectionReq(String acceptanceNo, Long projectId,
            String qualifiedQty, String unqualifiedQty, Long sourceAcceptanceId, Long reworkId) {
        return acceptanceReq(acceptanceNo, projectId, qualifiedQty, unqualifiedQty,
                ProjectAcceptanceTypeEnum.REINSPECTION.getType(), sourceAcceptanceId, reworkId);
    }

    private ProjectAcceptanceSaveReqVO acceptanceReq(String acceptanceNo, Long projectId,
            String qualifiedQty, String unqualifiedQty, String acceptanceType,
            Long sourceAcceptanceId, Long reworkId) {
        BigDecimal qualified = new BigDecimal(qualifiedQty);
        BigDecimal unqualified = new BigDecimal(unqualifiedQty);
        ProjectAcceptanceSaveReqVO reqVO = new ProjectAcceptanceSaveReqVO();
        reqVO.setAcceptanceNo(acceptanceNo);
        reqVO.setProjectId(projectId);
        reqVO.setBatchQty(qualified.add(unqualified));
        reqVO.setAcceptanceType(acceptanceType);
        reqVO.setSourceAcceptanceId(sourceAcceptanceId);
        reqVO.setReworkId(reworkId);
        reqVO.setAcceptanceDate(LocalDate.of(2026, 7, 13));
        reqVO.setQualifiedQty(qualified);
        reqVO.setUnqualifiedQty(unqualified);
        reqVO.setReworkReason("尺寸不合格");
        reqVO.setReworkRequirement("整改后复验");
        reqVO.setRemark("MySQL integration");
        return reqVO;
    }

    private ProjectReworkFinishReqVO finishReq() {
        ProjectReworkFinishReqVO reqVO = new ProjectReworkFinishReqVO();
        reqVO.setCostAmount(BigDecimal.ZERO.setScale(2));
        reqVO.setRemark("返修完成");
        return reqVO;
    }

    private ProjectBaseSaveReqVO projectUpdateReq(ProjectBaseDO project, String productQty) {
        ProjectBaseSaveReqVO reqVO = new ProjectBaseSaveReqVO();
        reqVO.setId(project.getId());
        reqVO.setProjectCode(project.getProjectCode());
        reqVO.setProjectName(project.getProjectName());
        reqVO.setProductQty(new BigDecimal(productQty));
        reqVO.setStatus(project.getStatus());
        return reqVO;
    }

    private ProjectReworkRecordDO reworkByAcceptance(Long acceptanceId) {
        return projectReworkRecordMapper.selectOne(new LambdaQueryWrapper<ProjectReworkRecordDO>()
                .eq(ProjectReworkRecordDO::getAcceptanceId, acceptanceId));
    }

    private List<ProjectAcceptanceRecordDO> acceptanceRecords(Long projectId) {
        return projectAcceptanceRecordMapper.selectList(
                new LambdaQueryWrapper<ProjectAcceptanceRecordDO>()
                        .eq(ProjectAcceptanceRecordDO::getProjectId, projectId)
                        .orderByAsc(ProjectAcceptanceRecordDO::getId));
    }

    private List<ProjectAcceptanceRecordDO> effectiveAcceptanceRecords(Long projectId) {
        return projectAcceptanceRecordMapper.selectList(
                new LambdaQueryWrapper<ProjectAcceptanceRecordDO>()
                        .eq(ProjectAcceptanceRecordDO::getProjectId, projectId)
                        .ne(ProjectAcceptanceRecordDO::getStatus, ProjectAcceptanceStatusEnum.VOIDED.getStatus())
                        .orderByAsc(ProjectAcceptanceRecordDO::getId));
    }

    private List<ProjectReworkRecordDO> reworkRecords(Long projectId) {
        return projectReworkRecordMapper.selectList(new LambdaQueryWrapper<ProjectReworkRecordDO>()
                .eq(ProjectReworkRecordDO::getProjectId, projectId)
                .orderByAsc(ProjectReworkRecordDO::getId));
    }

    private List<Throwable> runConcurrently(Runnable first, Runnable second) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Throwable> firstFuture = executor.submit(() -> runAfterBarrier(first, ready, start));
            Future<Throwable> secondFuture = executor.submit(() -> runAfterBarrier(second, ready, start));
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            return Arrays.asList(firstFuture.get(20, TimeUnit.SECONDS),
                    secondFuture.get(20, TimeUnit.SECONDS));
        } finally {
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    private List<Throwable> runWithFirstProjectLock(
            Long projectId, Runnable lockedAction, Runnable contender) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch lockAcquired = new CountDownLatch(1);
        CountDownLatch contenderReady = new CountDownLatch(1);
        try {
            Future<Throwable> lockedFuture = executor.submit(() -> {
                try {
                    new TransactionTemplate(transactionManager).execute(status -> {
                        assertNotNull(projectBaseMapper.selectByIdForUpdate(projectId));
                        lockAcquired.countDown();
                        awaitLatch(contenderReady, "project lock contender");
                        lockedAction.run();
                        return null;
                    });
                    return null;
                } catch (Throwable throwable) {
                    return throwable;
                }
            });
            Future<Throwable> contenderFuture = executor.submit(() -> {
                contenderReady.countDown();
                awaitLatch(lockAcquired, "project row lock");
                try {
                    contender.run();
                    return null;
                } catch (Throwable throwable) {
                    return throwable;
                }
            });
            return Arrays.asList(lockedFuture.get(20, TimeUnit.SECONDS),
                    contenderFuture.get(20, TimeUnit.SECONDS));
        } finally {
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    private Throwable runAfterBarrier(
            Runnable action, CountDownLatch ready, CountDownLatch start) {
        ready.countDown();
        try {
            awaitLatch(start, "concurrent start");
            action.run();
            return null;
        } catch (Throwable throwable) {
            return throwable;
        }
    }

    private void awaitLatch(CountDownLatch latch, String label) {
        try {
            if (!latch.await(10, TimeUnit.SECONDS)) {
                throw new AssertionError(label + " timed out");
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new AssertionError(label + " interrupted", ex);
        }
    }

    private void assertBigDecimal(String expected, BigDecimal actual) {
        assertNotNull(actual);
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

    private void assertServiceCode(ErrorCode errorCode, Runnable action) {
        ServiceException exception = assertThrows(ServiceException.class, action::run);
        assertEquals(errorCode.getCode(), exception.getCode());
    }

    private void assertServiceCode(ErrorCode errorCode, Throwable throwable) {
        assertTrue(throwable instanceof ServiceException, String.valueOf(throwable));
        assertEquals(errorCode.getCode(), ((ServiceException) throwable).getCode());
    }

}
