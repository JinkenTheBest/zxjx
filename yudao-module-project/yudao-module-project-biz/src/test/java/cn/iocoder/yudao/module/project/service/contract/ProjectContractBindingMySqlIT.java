package cn.iocoder.yudao.module.project.service.contract;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.biz.system.permission.PermissionCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.permission.dto.DeptDataPermissionRespDTO;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.datapermission.config.YudaoDataPermissionAutoConfiguration;
import cn.iocoder.yudao.framework.datapermission.core.db.DataPermissionRuleHandler;
import cn.iocoder.yudao.framework.datapermission.core.rule.dept.DeptDataPermissionRule;
import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.contract.vo.ProjectContractPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.contract.vo.ProjectContractSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.contract.ProjectContractDO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.operationlog.ProjectOperationLogDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.receipt.ProjectReceiptRecordDO;
import cn.iocoder.yudao.module.project.dal.mysql.contract.ProjectContractMapper;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostLedgerMapper;
import cn.iocoder.yudao.module.project.dal.mysql.operationlog.ProjectOperationLogMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.receipt.ProjectReceiptRecordMapper;
import cn.iocoder.yudao.module.project.framework.datapermission.config.ProjectDataPermissionConfiguration;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogServiceImpl;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.context.annotation.Import;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.DataPermissionInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.CONTRACT_ORDER_ALREADY_BOUND;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.CONTRACT_STATUS_INVALID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@Import({ProjectContractServiceImpl.class, ProjectContractBindingServiceImpl.class,
        ProjectOperationLogServiceImpl.class, ProjectDataPermissionConfiguration.class,
        YudaoDataPermissionAutoConfiguration.class, ProjectContractBindingMySqlIT.TestDataPermissionConfiguration.class})
class ProjectContractBindingMySqlIT extends BaseDbUnitTest {

    private static final Long TENANT_ID = 930078L;
    private static final Long TEST_OPERATOR_USER_ID = 30L;

    @TestConfiguration(proxyBeanMethods = false)
    static class TestDataPermissionConfiguration {

        @Bean
        DeptDataPermissionRule deptDataPermissionRule(PermissionCommonApi permissionApi) {
            DeptDataPermissionRule rule = new DeptDataPermissionRule(permissionApi);
            new ProjectDataPermissionConfiguration().projectDeptDataPermissionRuleCustomizer().customize(rule);
            return rule;
        }
    }

    @Resource
    private ProjectContractService projectContractService;
    @Resource
    private ProjectContractBindingService projectContractBindingService;
    @Resource
    private ProjectContractMapper projectContractMapper;
    @Resource
    private ProjectBaseMapper projectBaseMapper;
    @Resource
    private ProjectCostLedgerMapper projectCostLedgerMapper;
    @Resource
    private ProjectReceiptRecordMapper projectReceiptRecordMapper;
    @Resource
    private ProjectOperationLogMapper projectOperationLogMapper;
    @Resource
    private ProjectOperationLogService projectOperationLogService;
    @SpyBean
    private ProjectOperationLogMapper operationLogMapperSpy;
    @Resource
    private DataSource dataSource;
    @Resource
    private MybatisPlusInterceptor mybatisPlusInterceptor;
    @Resource
    private DataPermissionRuleHandler dataPermissionRuleHandler;

    @MockBean
    private ProjectCustomIndexService projectCustomIndexService;

    @MockBean
    private ProjectContractFinancialFieldPolicy projectContractFinancialFieldPolicy;

    @MockBean
    private PermissionCommonApi permissionCommonApi;

    @BeforeEach
    void setTenantContext() {
        TenantContextHolder.setTenantId(TENANT_ID);
        if (mybatisPlusInterceptor.getInterceptors().stream()
                .noneMatch(TenantLineInnerInterceptor.class::isInstance)) {
            MyBatisUtils.addInterceptor(mybatisPlusInterceptor, new TenantLineInnerInterceptor(
                    new TenantDatabaseInterceptor(new TenantProperties())), 0);
        }
        if (mybatisPlusInterceptor.getInterceptors().stream()
                .noneMatch(DataPermissionInterceptor.class::isInstance)) {
            MyBatisUtils.addInterceptor(mybatisPlusInterceptor,
                    new DataPermissionInterceptor(dataPermissionRuleHandler), 0);
        }
        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
        jdbcTemplate.update("DELETE FROM project_operation_log");
        jdbcTemplate.update("DELETE FROM project_cost_ledger");
        jdbcTemplate.update("DELETE FROM project_receipt_record");
        jdbcTemplate.update("DELETE FROM project_base");
        jdbcTemplate.update("DELETE FROM project_contract");
    }

    @AfterEach
    void clearTenantContext() {
        TenantContextHolder.clear();
    }

    @Test
    void testOneContractBindsMultipleOrderStatusesWithoutFinancialMutation() {
        Long contractId = createContract("MYSQL-MULTI-001", Arrays.asList("/files/a.pdf", "/files/b.pdf"));
        ProjectBaseDO opened = createProject("MYSQL-PJ-OPENED", "opened");
        ProjectBaseDO delivered = createProject("MYSQL-PJ-DELIVERED", "delivered");
        seedFinancialFacts(opened.getId(), 1L);
        seedFinancialFacts(delivered.getId(), 2L);
        Map<String, Object> openedBefore = financialSnapshot(opened.getId());
        Map<String, Object> deliveredBefore = financialSnapshot(delivered.getId());

        projectContractBindingService.bind(contractId, opened.getId(), 30L);
        projectContractBindingService.bind(contractId, delivered.getId(), 30L);

        ProjectContractDO storedContract = projectContractMapper.selectById(contractId);
        assertEquals("MYSQL-MULTI-001", storedContract.getContractNo());
        assertEquals(Arrays.asList("/files/a.pdf", "/files/b.pdf"), storedContract.getAttachmentUrls());
        assertEquals(contractId, projectBaseMapper.selectById(opened.getId()).getContractId());
        assertEquals(contractId, projectBaseMapper.selectById(delivered.getId()).getContractId());
        assertEquals(openedBefore, financialSnapshot(opened.getId()));
        assertEquals(deliveredBefore, financialSnapshot(delivered.getId()));
        Map<Long, List<Long>> associations = projectContractBindingService
                .getProjectIdsByContractIds(Collections.singletonList(contractId));
        assertEquals(Arrays.asList(opened.getId(), delivered.getId()), associations.get(contractId));
        List<ProjectOperationLogDO> logs = operationLogs(opened.getId(), delivered.getId());
        assertEquals(2, logs.size());
        assertTrue(logs.stream().allMatch(log -> "contract_bind".equals(log.getActionType())));
        assertTrue(logs.stream().allMatch(this::containsOnlyContractIdSnapshots), logs.toString());
    }

    @Test
    void testContractPageFiltersBeforeSqlLimitAndKeepsVisibleTotal() {
        Long visibleContractId = createContract("MYSQL-PAGE-VISIBLE", null);
        Long hiddenContractId = createContract("MYSQL-PAGE-HIDDEN", null);
        createProjectWithContract("MYSQL-PAGE-VISIBLE-PROJECT", 100L, visibleContractId);
        createProjectWithContract("MYSQL-PAGE-HIDDEN-PROJECT", 200L, hiddenContractId);
        TenantContextHolder.setTenantId(TENANT_ID + 1);
        Long otherTenantContractId = createContract("MYSQL-PAGE-OTHER-TENANT", null);
        TenantContextHolder.setTenantId(TENANT_ID);

        ProjectContractPageReqVO rawPageOne = new ProjectContractPageReqVO();
        rawPageOne.setPageNo(1);
        rawPageOne.setPageSize(1);
        ProjectContractPageReqVO rawPageTwo = new ProjectContractPageReqVO();
        rawPageTwo.setPageNo(2);
        rawPageTwo.setPageSize(1);
        assertEquals(hiddenContractId, projectContractMapper.selectPage(rawPageOne).getList().get(0).getId());
        assertEquals(visibleContractId, projectContractMapper.selectPage(rawPageTwo).getList().get(0).getId());

        DeptDataPermissionRespDTO permission = new DeptDataPermissionRespDTO()
                .setAll(false).setDeptIds(Collections.singleton(100L)).setSelf(false);
        when(permissionCommonApi.getDeptDataPermission(9001L)).thenReturn(permission);
        LoginUser loginUser = new LoginUser().setId(9001L).setUserType(UserTypeEnum.ADMIN.getValue());
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUser).thenReturn(loginUser);
            security.when(SecurityFrameworkUtils::skipPermissionCheck).thenReturn(false);

            PageResult<ProjectContractDO> visiblePage = projectContractService.getContractPage(rawPageOne);

            assertEquals(Collections.singletonList(visibleContractId), visiblePage.getList().stream()
                    .map(ProjectContractDO::getId).collect(Collectors.toList()));
            assertEquals(1L, visiblePage.getTotal());
            assertTrue(visiblePage.getList().stream().noneMatch(contract ->
                    otherTenantContractId.equals(contract.getId())));
        }
    }

    @Test
    void testContractPageIgnoresLogicalDeletedProjectsAndCountsMixedAssociationOnce() {
        Long deletedVisibleContractId = createContract("MYSQL-DELETED-VISIBLE", null);
        Long deletedHiddenContractId = createContract("MYSQL-DELETED-HIDDEN", null);
        Long activeVisibleContractId = createContract("MYSQL-ACTIVE-VISIBLE", null);
        Long activeHiddenContractId = createContract("MYSQL-ACTIVE-HIDDEN", null);
        Long mixedContractId = createContract("MYSQL-MIXED-ACTIVE-DELETED", null);

        createDeletedProjectWithContract("MYSQL-DELETED-VISIBLE-PROJECT", 100L, deletedVisibleContractId);
        createDeletedProjectWithContract("MYSQL-DELETED-HIDDEN-PROJECT", 200L, deletedHiddenContractId);
        createProjectWithContract("MYSQL-ACTIVE-VISIBLE-PROJECT", 100L, activeVisibleContractId);
        createProjectWithContract("MYSQL-ACTIVE-HIDDEN-PROJECT", 200L, activeHiddenContractId);
        createProjectWithContract("MYSQL-MIXED-ACTIVE-PROJECT", 100L, mixedContractId);
        createDeletedProjectWithContract("MYSQL-MIXED-DELETED-PROJECT", 200L, mixedContractId);

        DeptDataPermissionRespDTO permission = new DeptDataPermissionRespDTO()
                .setAll(false).setDeptIds(Collections.singleton(100L)).setSelf(false);
        when(permissionCommonApi.getDeptDataPermission(9002L)).thenReturn(permission);
        LoginUser loginUser = new LoginUser().setId(9002L).setUserType(UserTypeEnum.ADMIN.getValue());
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUser).thenReturn(loginUser);
            security.when(SecurityFrameworkUtils::skipPermissionCheck).thenReturn(false);

            List<Long> visibleIds = projectContractMapper.selectVisibleContractIds(null, null, null, 0, 20);
            long visibleTotal = projectContractMapper.selectVisibleContractCount(null, null, null);
            List<Long> unboundIds = DataPermissionUtils.executeIgnore(
                    () -> projectContractMapper.selectUnboundContractIds(null, null, null, 0, 20));
            long unboundTotal = DataPermissionUtils.executeIgnore(
                    () -> projectContractMapper.selectUnboundContractCount(null, null, null));
            ProjectContractPageReqVO pageReqVO = new ProjectContractPageReqVO();
            pageReqVO.setPageNo(1);
            pageReqVO.setPageSize(20);
            PageResult<ProjectContractDO> page = projectContractService.getContractPage(pageReqVO);

            assertEquals(Arrays.asList(mixedContractId, activeVisibleContractId), visibleIds);
            assertEquals(2L, visibleTotal);
            assertEquals(Arrays.asList(deletedHiddenContractId, deletedVisibleContractId), unboundIds);
            assertEquals(2L, unboundTotal);
            assertEquals(4L, page.getTotal());
            assertEquals(4, page.getList().size());
            assertTrue(page.getList().stream().anyMatch(contract ->
                    deletedVisibleContractId.equals(contract.getId())));
            assertTrue(page.getList().stream().anyMatch(contract ->
                    deletedHiddenContractId.equals(contract.getId())));
            assertTrue(page.getList().stream().anyMatch(contract ->
                    activeVisibleContractId.equals(contract.getId())));
            assertTrue(page.getList().stream().anyMatch(contract ->
                    mixedContractId.equals(contract.getId())));
            assertTrue(page.getList().stream().noneMatch(contract ->
                    activeHiddenContractId.equals(contract.getId())));
            assertEquals(1L, page.getList().stream()
                    .filter(contract -> mixedContractId.equals(contract.getId())).count());
        }
    }

    @Test
    void testOperationLogProjectScopeUsesSqlOrPaginationAndDataPermission() {
        ProjectBaseDO visibleProject = createProject("MYSQL-LOG-PROJECT-VISIBLE", "opened");
        createScopeLog("project", visibleProject.getId(), visibleProject.getId(), "project_update");
        createScopeLog("project_contract", 2001L, visibleProject.getId(), "contract_bind");
        createScopeLog("project_contract", 2002L, visibleProject.getId(), "contract_unbind");
        createScopeLog("project_contract", 2003L, visibleProject.getId(), "contract_transfer");
        createScopeLog("project_contract", 2004L, visibleProject.getId(), "contract_void");
        createScopeLog("project_contract", 2005L, visibleProject.getId(), "update");

        DeptDataPermissionRespDTO permission = new DeptDataPermissionRespDTO()
                .setAll(false).setDeptIds(Collections.singleton(40L)).setSelf(false);
        try (MockedStatic<SecurityFrameworkUtils> security = asUser(9001L, permission)) {
            PageParam first = new PageParam().setPageNo(1).setPageSize(2);
            PageParam second = new PageParam().setPageNo(2).setPageSize(2);
            PageResult<ProjectOperationLogDO> firstPage =
                    projectOperationLogService.getProjectOperationLogPage(visibleProject.getId(), first);
            PageResult<ProjectOperationLogDO> secondPage =
                    projectOperationLogService.getProjectOperationLogPage(visibleProject.getId(), second);

            assertEquals(4L, firstPage.getTotal());
            assertEquals(4L, secondPage.getTotal());
            assertEquals(2, firstPage.getList().size());
            assertEquals(2, secondPage.getList().size());
            List<String> actions = new ArrayList<>();
            actions.addAll(firstPage.getList().stream().map(ProjectOperationLogDO::getActionType)
                    .collect(Collectors.toList()));
            actions.addAll(secondPage.getList().stream().map(ProjectOperationLogDO::getActionType)
                    .collect(Collectors.toList()));
            assertTrue(actions.containsAll(Arrays.asList("project_update", "contract_bind",
                    "contract_unbind", "contract_transfer")));
            assertTrue(actions.stream().noneMatch(action -> "contract_void".equals(action) || "update".equals(action)));
        }
    }

    @Test
    void testOperationLogProjectScopeRejectsHiddenDeletedAndCrossTenantProjects() {
        ProjectBaseDO hiddenProject = createProjectWithContract("MYSQL-LOG-PROJECT-HIDDEN", 200L, null);
        ProjectBaseDO deletedProject = createProjectWithContract("MYSQL-LOG-PROJECT-DELETED", 40L, null);
        new JdbcTemplate(dataSource).update("UPDATE project_base SET deleted = 1 WHERE id = ?", deletedProject.getId());
        TenantContextHolder.setTenantId(TENANT_ID + 1);
        ProjectBaseDO otherTenantProject = createProjectWithContract("MYSQL-LOG-PROJECT-OTHER", 40L, null);
        TenantContextHolder.setTenantId(TENANT_ID);

        DeptDataPermissionRespDTO permission = new DeptDataPermissionRespDTO()
                .setAll(false).setDeptIds(Collections.singleton(40L)).setSelf(false);
        try (MockedStatic<SecurityFrameworkUtils> security = asUser(9001L, permission)) {
            assertServiceCode(() -> projectOperationLogService.getProjectOperationLogPage(
                    hiddenProject.getId(), pageParam()), 1_050_100_000);
            assertServiceCode(() -> projectOperationLogService.getProjectOperationLogPage(
                    deletedProject.getId(), pageParam()), 1_050_100_000);
            assertServiceCode(() -> projectOperationLogService.getProjectOperationLogPage(
                    otherTenantProject.getId(), pageParam()), 1_050_100_000);
        }
    }

    @Test
    void testOperationLogContractScopeReadsOnlyVisibleVoidWithoutProjectAndUnboundDraft() {
        Long unboundContractId = createContract("MYSQL-LOG-CONTRACT-UNBOUND", null);
        createScopeLog("project_contract", unboundContractId, null, "contract_void");
        createScopeLog("project_contract", unboundContractId, 999L, "contract_void");
        createScopeLog("project_contract", unboundContractId, null, "contract_bind");

        DeptDataPermissionRespDTO allPermission = new DeptDataPermissionRespDTO()
                .setAll(true).setDeptIds(Collections.emptySet()).setSelf(false);
        try (MockedStatic<SecurityFrameworkUtils> security = asUser(9001L, allPermission)) {
            PageResult<ProjectOperationLogDO> page = projectOperationLogService
                    .getContractOperationLogPage(unboundContractId, new PageParam().setPageNo(1).setPageSize(10));
            assertEquals(1L, page.getTotal());
            assertEquals(1, page.getList().size());
            assertEquals("contract_void", page.getList().get(0).getActionType());
            assertEquals(null, page.getList().get(0).getProjectId());

            Long visibleAssociatedContractId = createContract("MYSQL-LOG-CONTRACT-VISIBLE", null);
            createProjectWithContract("MYSQL-LOG-CONTRACT-VISIBLE-PROJECT", 40L,
                    visibleAssociatedContractId);
            createScopeLog("project_contract", visibleAssociatedContractId, null, "contract_void");
            PageResult<ProjectOperationLogDO> associatedPage = projectOperationLogService
                    .getContractOperationLogPage(visibleAssociatedContractId,
                            new PageParam().setPageNo(1).setPageSize(10));
            assertEquals(1L, associatedPage.getTotal());
            assertEquals(visibleAssociatedContractId, associatedPage.getList().get(0).getBizId());
        }
    }

    @Test
    void testOperationLogContractScopeRejectsMixedHiddenDeletedAndCrossTenantContractsBeforeMapper() {
        Long mixedContractId = createContract("MYSQL-LOG-CONTRACT-MIXED", null);
        createProjectWithContract("MYSQL-LOG-CONTRACT-VISIBLE", 40L, mixedContractId);
        createProjectWithContract("MYSQL-LOG-CONTRACT-HIDDEN", 200L, mixedContractId);
        Long deletedContractId = createContract("MYSQL-LOG-CONTRACT-DELETED", null);
        new JdbcTemplate(dataSource).update("UPDATE project_contract SET deleted = 1 WHERE id = ?", deletedContractId);
        TenantContextHolder.setTenantId(TENANT_ID + 1);
        Long otherTenantContractId = createContract("MYSQL-LOG-CONTRACT-OTHER", null);
        TenantContextHolder.setTenantId(TENANT_ID);
        PageParam pageParam = pageParam();

        DeptDataPermissionRespDTO permission = new DeptDataPermissionRespDTO()
                .setAll(false).setDeptIds(Collections.singleton(40L)).setSelf(false);
        try (MockedStatic<SecurityFrameworkUtils> security = asUser(9001L, permission)) {
            assertServiceCode(() -> projectOperationLogService.getContractOperationLogPage(
                    mixedContractId, pageParam), 1_050_401_100);
            assertServiceCode(() -> projectOperationLogService.getContractOperationLogPage(
                    deletedContractId, pageParam), 1_050_401_100);
            assertServiceCode(() -> projectOperationLogService.getContractOperationLogPage(
                    otherTenantContractId, pageParam), 1_050_401_100);
        }
        verify(operationLogMapperSpy, never()).selectContractPage(any(Long.class), any(PageParam.class));
    }

    @Test
    void testVoidedSourceCanExitButCannotReceiveNewOrder() {
        Long sourceId = createContract("MYSQL-SOURCE-001", null);
        Long targetId = createContract("MYSQL-TARGET-001", Collections.singletonList("/files/target.pdf"));
        ProjectBaseDO project = createProject("MYSQL-PJ-TRANSFER", "warranty");
        ProjectBaseDO rejected = createProject("MYSQL-PJ-REJECTED", "draft");
        seedFinancialFacts(project.getId(), 3L);
        Map<String, Object> before = financialSnapshot(project.getId());
        projectContractBindingService.bind(sourceId, project.getId(), 30L);
        projectContractService.voidContract(sourceId, TEST_OPERATOR_USER_ID);

        assertServiceCode(() -> projectContractBindingService.bind(sourceId, rejected.getId(), 30L),
                CONTRACT_STATUS_INVALID.getCode());
        assertNull(projectBaseMapper.selectById(rejected.getId()).getContractId());

        projectContractBindingService.transfer(project.getId(), targetId, "合同主体调整", 30L);
        projectContractBindingService.unbind(project.getId(), "客户要求拆分", 30L);

        assertNull(projectBaseMapper.selectById(project.getId()).getContractId());
        assertEquals(before, financialSnapshot(project.getId()));
        List<ProjectOperationLogDO> logs = operationLogs(project.getId());
        assertEquals(Arrays.asList("contract_bind", "contract_transfer", "contract_unbind"),
                logs.stream().map(ProjectOperationLogDO::getActionType).collect(Collectors.toList()));
        assertTrue(logs.stream().allMatch(this::containsOnlyContractIdSnapshots), logs.toString());
    }

    @Test
    void testConcurrentBindLeavesOneFinalContractAndOneLog() throws Exception {
        Long firstContractId = createContract("MYSQL-RACE-A", null);
        Long secondContractId = createContract("MYSQL-RACE-B", null);
        ProjectBaseDO project = createProject("MYSQL-PJ-RACE", "pending_acceptance");
        seedFinancialFacts(project.getId(), 4L);
        Map<String, Object> before = financialSnapshot(project.getId());

        List<Throwable> outcomes = runConcurrently(
                () -> projectContractBindingService.bind(firstContractId, project.getId(), 31L),
                () -> projectContractBindingService.bind(secondContractId, project.getId(), 32L));

        assertEquals(1L, outcomes.stream().filter(item -> item == null).count(), outcomes.toString());
        Throwable failure = outcomes.stream().filter(item -> item != null).findFirst().orElse(null);
        assertNotNull(failure);
        assertTrue(failure instanceof ServiceException, String.valueOf(failure));
        assertEquals(CONTRACT_ORDER_ALREADY_BOUND.getCode(), ((ServiceException) failure).getCode());
        Long finalContractId = projectBaseMapper.selectById(project.getId()).getContractId();
        assertTrue(firstContractId.equals(finalContractId) || secondContractId.equals(finalContractId));
        assertEquals(1, operationLogs(project.getId()).size());
        assertEquals(before, financialSnapshot(project.getId()));
    }

    @Test
    void testConcurrentTransferToSameTargetLeavesOneBindingAndOneTransferLog() throws Exception {
        Long sourceContractId = createContract("MYSQL-RACE-TRANSFER-SOURCE", null);
        Long targetContractId = createContract("MYSQL-RACE-TRANSFER-TARGET", null);
        ProjectBaseDO project = createProject("MYSQL-PJ-RACE-TRANSFER", "opened");
        seedFinancialFacts(project.getId(), 5L);
        projectContractBindingService.bind(sourceContractId, project.getId(), 30L);
        Map<String, Object> before = financialSnapshot(project.getId());

        List<Throwable> outcomes = runConcurrently(
                () -> projectContractBindingService.transfer(project.getId(), targetContractId,
                        "first concurrent transfer", 31L),
                () -> projectContractBindingService.transfer(project.getId(), targetContractId,
                        "second concurrent transfer", 32L));

        assertTrue(outcomes.stream().allMatch(item -> item == null), outcomes.toString());
        assertEquals(targetContractId, projectBaseMapper.selectById(project.getId()).getContractId());
        List<ProjectOperationLogDO> logs = operationLogs(project.getId());
        assertEquals(1L, logs.stream().filter(log -> "contract_bind".equals(log.getActionType())).count());
        assertEquals(1L, logs.stream().filter(log -> "contract_transfer".equals(log.getActionType())).count());
        assertEquals(2, logs.size());
        assertTrue(logs.stream().allMatch(this::containsOnlyContractIdSnapshots), logs.toString());
        assertEquals(before, financialSnapshot(project.getId()));
    }

    @Test
    void testConcurrentTransferAndUnbindLeaveSingleStateAndNoDuplicateLogs() throws Exception {
        Long sourceContractId = createContract("MYSQL-RACE-MIXED-SOURCE", null);
        Long targetContractId = createContract("MYSQL-RACE-MIXED-TARGET", null);
        ProjectBaseDO project = createProject("MYSQL-PJ-RACE-MIXED", "opened");
        seedFinancialFacts(project.getId(), 6L);
        projectContractBindingService.bind(sourceContractId, project.getId(), 30L);
        Map<String, Object> before = financialSnapshot(project.getId());

        List<Throwable> outcomes = runConcurrently(
                () -> projectContractBindingService.transfer(project.getId(), targetContractId,
                        "concurrent transfer", 31L),
                () -> projectContractBindingService.unbind(project.getId(), "concurrent unbind", 32L));

        assertTrue(outcomes.stream().allMatch(item -> item == null), outcomes.toString());
        Long finalContractId = projectBaseMapper.selectById(project.getId()).getContractId();
        assertTrue(finalContractId == null || targetContractId.equals(finalContractId),
                "unexpected final contract: " + finalContractId);
        List<ProjectOperationLogDO> logs = operationLogs(project.getId());
        assertEquals(1L, logs.stream().filter(log -> "contract_bind".equals(log.getActionType())).count());
        assertEquals(1L, logs.stream().filter(log -> "contract_transfer".equals(log.getActionType())).count());
        assertEquals(1L, logs.stream().filter(log -> "contract_unbind".equals(log.getActionType())).count());
        assertEquals(3, logs.size());
        assertTrue(logs.stream().allMatch(this::containsOnlyContractIdSnapshots));
        assertEquals(before, financialSnapshot(project.getId()));
    }

    private Long createContract(String contractNo, List<String> attachmentUrls) {
        ProjectContractSaveReqVO reqVO = new ProjectContractSaveReqVO();
        reqVO.setContractNo(contractNo);
        reqVO.setAttachmentUrls(attachmentUrls);
        reqVO.setRemark("MySQL contract verification");
        Long contractId = projectContractService.createContract(reqVO);
        new JdbcTemplate(dataSource).update("UPDATE project_contract SET tenant_id = ? WHERE id = ?",
                TenantContextHolder.getRequiredTenantId(), contractId);
        return contractId;
    }

    private ProjectBaseDO createProject(String projectCode, String status) {
        ProjectBaseDO project = ProjectBaseDO.builder()
                .projectCode(projectCode)
                .projectName(projectCode)
                .productQty(BigDecimal.ONE.setScale(4))
                .productUnit("set")
                .ownerUserId(30L)
                .ownerDeptId(40L)
                .status(status)
                .acceptanceStatus("pending")
                .contractAmount(new BigDecimal("1000.00"))
                .receivedAmount(new BigDecimal("300.00"))
                .totalCostAmount(new BigDecimal("200.00"))
                .profitAmount(new BigDecimal("800.00"))
                .profitRate(new BigDecimal("0.8000"))
                .progressPercent(BigDecimal.ZERO.setScale(4))
                .build();
        projectBaseMapper.insert(project);
        new JdbcTemplate(dataSource).update("UPDATE project_base SET tenant_id = ? WHERE id = ?",
                TenantContextHolder.getRequiredTenantId(), project.getId());
        return project;
    }

    private ProjectBaseDO createProjectWithContract(String projectCode, Long ownerDeptId, Long contractId) {
        ProjectBaseDO project = ProjectBaseDO.builder()
                .projectCode(projectCode)
                .projectName(projectCode)
                .productQty(BigDecimal.ONE.setScale(4))
                .productUnit("set")
                .ownerUserId(30L)
                .ownerDeptId(ownerDeptId)
                .status("opened")
                .acceptanceStatus("pending")
                .contractId(contractId)
                .build();
        projectBaseMapper.insert(project);
        new JdbcTemplate(dataSource).update("UPDATE project_base SET tenant_id = ? WHERE id = ?",
                TenantContextHolder.getRequiredTenantId(), project.getId());
        return project;
    }

    private ProjectBaseDO createDeletedProjectWithContract(String projectCode, Long ownerDeptId, Long contractId) {
        ProjectBaseDO project = createProjectWithContract(projectCode, ownerDeptId, contractId);
        new JdbcTemplate(dataSource).update("UPDATE project_base SET deleted = 1 WHERE id = ?", project.getId());
        return project;
    }

    private void seedFinancialFacts(Long projectId, Long suffix) {
        projectCostLedgerMapper.insert(ProjectCostLedgerDO.builder()
                .projectId(projectId)
                .sourceType("contract-test")
                .sourceId(suffix)
                .costType("material")
                .amount(new BigDecimal("200.00"))
                .occurDate(LocalDate.of(2026, 7, 14))
                .remark("must stay order-owned")
                .build());
        projectReceiptRecordMapper.insert(ProjectReceiptRecordDO.builder()
                .receiptNo("MYSQL-RECEIPT-" + suffix)
                .projectId(projectId)
                .receiptAmount(new BigDecimal("300.00"))
                .receiptDate(LocalDate.of(2026, 7, 14))
                .payerName("Customer")
                .approvalStatus("approved")
                .remark("must stay order-owned")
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

    private List<ProjectOperationLogDO> operationLogs(Long... projectIds) {
        return projectOperationLogMapper.selectList(new LambdaQueryWrapper<ProjectOperationLogDO>()
                .in(ProjectOperationLogDO::getProjectId, Arrays.asList(projectIds))
                .orderByAsc(ProjectOperationLogDO::getId));
    }

    private boolean containsOnlyContractIdSnapshots(ProjectOperationLogDO log) {
        return log.getBeforeSnapshot() != null && log.getAfterSnapshot() != null
                && isEmptyOrContractIdSnapshot(log.getBeforeSnapshot())
                && isEmptyOrContractIdSnapshot(log.getAfterSnapshot());
    }

    private boolean isEmptyOrContractIdSnapshot(Map<String, Object> snapshot) {
        return snapshot.isEmpty() || Collections.singleton("contractId").equals(snapshot.keySet());
    }

    private PageParam pageParam() {
        return new PageParam().setPageNo(1).setPageSize(20);
    }

    private MockedStatic<SecurityFrameworkUtils> asUser(Long userId,
            DeptDataPermissionRespDTO permission) {
        when(permissionCommonApi.getDeptDataPermission(userId)).thenReturn(permission);
        MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class);
        LoginUser loginUser = new LoginUser().setId(userId).setUserType(UserTypeEnum.ADMIN.getValue());
        security.when(SecurityFrameworkUtils::getLoginUser).thenReturn(loginUser);
        security.when(SecurityFrameworkUtils::skipPermissionCheck).thenReturn(false);
        return security;
    }

    private void createScopeLog(String objectCode, Long bizId, Long projectId, String actionType) {
        projectOperationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode(objectCode)
                .bizId(bizId)
                .projectId(projectId)
                .actionType(actionType)
                .actionName(actionType)
                .operatorUserId(TEST_OPERATOR_USER_ID)
                .beforeSnapshot(Collections.emptyMap())
                .afterSnapshot(Collections.emptyMap())
                .build());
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
        TenantContextHolder.setTenantId(TENANT_ID);
        ready.countDown();
        try {
            if (!start.await(10, TimeUnit.SECONDS)) {
                return new AssertionError("concurrent start timed out");
            }
            action.run();
            return null;
        } catch (Throwable throwable) {
            return throwable;
        } finally {
            TenantContextHolder.clear();
        }
    }

    private void assertServiceCode(Runnable action, int expectedCode) {
        try {
            action.run();
        } catch (ServiceException ex) {
            assertEquals(expectedCode, ex.getCode());
            return;
        }
        throw new AssertionError("Expected ServiceException code " + expectedCode);
    }

}
