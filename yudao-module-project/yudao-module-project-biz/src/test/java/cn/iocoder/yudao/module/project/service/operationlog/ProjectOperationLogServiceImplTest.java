package cn.iocoder.yudao.module.project.service.operationlog;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.controller.admin.operationlog.vo.ProjectOperationLogPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.operationlog.ProjectOperationLogDO;
import cn.iocoder.yudao.module.project.dal.dataobject.contract.ProjectContractDO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostApplyDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductOutboundDO;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.report.ProjectWorkReportDO;
import cn.iocoder.yudao.module.project.dal.dataobject.delivery.ProjectDeliverySignoffDO;
import cn.iocoder.yudao.module.project.dal.dataobject.warranty.ProjectWarrantyDO;
import cn.iocoder.yudao.module.project.dal.mysql.operationlog.ProjectOperationLogMapper;
import cn.iocoder.yudao.module.project.dal.mysql.contract.ProjectContractMapper;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostApplyMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductOutboundMapper;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.report.ProjectWorkReportMapper;
import cn.iocoder.yudao.module.project.dal.mysql.delivery.ProjectDeliverySignoffMapper;
import cn.iocoder.yudao.module.project.dal.mysql.warranty.ProjectWarrantyMapper;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.core.handlers.IJsonTypeHandler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomLongId;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectOperationLogServiceImplTest extends BaseMockitoUnitTest {

    private static final Long TENANT_ID = 920079L;

    @InjectMocks
    private ProjectOperationLogServiceImpl projectOperationLogService;

    @Mock
    private ProjectOperationLogMapper projectOperationLogMapper;
    @Mock
    private ProjectContractMapper projectContractMapper;
    @Mock
    private ProjectBaseMapper projectBaseMapper;
    @Mock
    private ProjectProductOutboundMapper projectProductOutboundMapper;
    @Mock
    private ProjectDeliverySignoffMapper projectDeliverySignoffMapper;
    @Mock
    private ProjectCostApplyMapper projectCostApplyMapper;
    @Mock
    private ProjectMaterialRequisitionMapper projectMaterialRequisitionMapper;
    @Mock
    private ProjectPlanApprovalMapper projectPlanApprovalMapper;
    @Mock
    private ProjectWorkReportMapper projectWorkReportMapper;
    @Mock
    private ProjectWarrantyMapper projectWarrantyMapper;

    @BeforeEach
    void setTenantContext() {
        TenantContextHolder.setTenantId(TENANT_ID);
    }

    @AfterEach
    void clearTenantContext() {
        TenantContextHolder.clear();
    }

    @Test
    @SuppressWarnings("unchecked")
    void testSnapshotTypeHandler_serializesLocalDateTime() throws ReflectiveOperationException {
        Field beforeSnapshotField = ProjectOperationLogDO.class.getDeclaredField("beforeSnapshot");
        Field snapshotField = ProjectOperationLogDO.class.getDeclaredField("afterSnapshot");
        assertEquals(ProjectOperationLogDO.SnapshotTypeHandler.class,
                beforeSnapshotField.getAnnotation(TableField.class).typeHandler());
        TableField tableField = snapshotField.getAnnotation(TableField.class);
        assertEquals(ProjectOperationLogDO.SnapshotTypeHandler.class, tableField.typeHandler());
        IJsonTypeHandler<Object> typeHandler = (IJsonTypeHandler<Object>) tableField.typeHandler()
                .getConstructor(Class.class, Field.class)
                .newInstance(Map.class, snapshotField);
        IJsonTypeHandler<Object> singleArgumentTypeHandler = (IJsonTypeHandler<Object>) tableField.typeHandler()
                .getConstructor(Class.class)
                .newInstance(Map.class);
        Map<String, Object> snapshot = new LinkedHashMap<>();
        LocalDateTime confirmTime = LocalDateTime.of(2026, 7, 16, 22, 30);
        snapshot.put("confirmTime", confirmTime);

        String json = typeHandler.toJson(snapshot);
        Map<?, ?> parsedSnapshot = (Map<?, ?>) typeHandler.parse(json);

        assertTrue(json.contains("\"confirmTime\""));
        assertTrue(singleArgumentTypeHandler.toJson(snapshot).contains("\"confirmTime\""));
        assertEquals(confirmTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
                ((Number) parsedSnapshot.get("confirmTime")).longValue());
        assertThrows(RuntimeException.class, () -> typeHandler.parse("{"));
    }

    @Test
    void testCreateOperationLog_success() {
        doAnswer(invocation -> {
            ProjectOperationLogDO log = invocation.getArgument(0);
            log.setId(200L);
            return 1;
        }).when(projectOperationLogMapper).insert(any(ProjectOperationLogDO.class));
        ProjectOperationLogCreateReqDTO reqDTO = ProjectOperationLogCreateReqDTO.builder()
                .objectCode("project")
                .bizId(100L)
                .projectId(100L)
                .actionType("open")
                .actionName("开单")
                .reason("客户下单")
                .operatorUserId(randomLongId())
                .operatorDeptId(randomLongId())
                .beforeSnapshot(Collections.singletonMap("status", "draft"))
                .afterSnapshot(Collections.singletonMap("status", "opened"))
                .build();

        Long logId = projectOperationLogService.createOperationLog(reqDTO);

        assertEquals(200L, logId);
        ArgumentCaptor<ProjectOperationLogDO> logCaptor = ArgumentCaptor.forClass(ProjectOperationLogDO.class);
        verify(projectOperationLogMapper).insert(logCaptor.capture());
        ProjectOperationLogDO log = logCaptor.getValue();
        assertEquals("project", log.getObjectCode());
        assertEquals(100L, log.getBizId());
        assertEquals("open", log.getActionType());
        assertEquals("开单", log.getActionName());
        assertEquals("draft", log.getBeforeSnapshot().get("status"));
        assertEquals("opened", log.getAfterSnapshot().get("status"));
        assertEquals(TENANT_ID, log.getTenantId());
        assertNotNull(log.getOperateTime());
    }

    @Test
    void testCreateOperationLog_allowsNonNullEmptySnapshots() {
        doAnswer(invocation -> {
            ProjectOperationLogDO log = invocation.getArgument(0);
            log.setId(202L);
            return 1;
        }).when(projectOperationLogMapper).insert(any(ProjectOperationLogDO.class));
        ProjectOperationLogCreateReqDTO reqDTO = createValidReqDTOWithEmptySnapshots();

        Long logId = projectOperationLogService.createOperationLog(reqDTO);

        assertEquals(202L, logId);
        ArgumentCaptor<ProjectOperationLogDO> logCaptor = ArgumentCaptor.forClass(ProjectOperationLogDO.class);
        verify(projectOperationLogMapper).insert(logCaptor.capture());
        assertEquals(Collections.emptyMap(), logCaptor.getValue().getBeforeSnapshot());
        assertEquals(Collections.emptyMap(), logCaptor.getValue().getAfterSnapshot());
        assertEquals(30L, logCaptor.getValue().getOperatorUserId());
    }

    @Test
    void testCreateOperationLog_rejectsZeroInsertRowCount() {
        doAnswer(invocation -> 0)
                .when(projectOperationLogMapper).insert(any(ProjectOperationLogDO.class));
        ProjectOperationLogCreateReqDTO reqDTO = createValidReqDTOWithEmptySnapshots();

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> projectOperationLogService.createOperationLog(reqDTO));

        assertEquals("Failed to create project operation log: expected 1 inserted row, but got 0",
                exception.getMessage());
    }

    @Test
    void testCreateOperationLog_rejectsNonSingleInsertRowCount() {
        doAnswer(invocation -> 2)
                .when(projectOperationLogMapper).insert(any(ProjectOperationLogDO.class));
        ProjectOperationLogCreateReqDTO reqDTO = createValidReqDTOWithEmptySnapshots();

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> projectOperationLogService.createOperationLog(reqDTO));

        assertEquals("Failed to create project operation log: expected 1 inserted row, but got 2",
                exception.getMessage());
    }

    @Test
    void testCreateOperationLog_propagatesMapperException() {
        RuntimeException mapperException = new RuntimeException("operation log insert failed");
        doAnswer(invocation -> {
            throw mapperException;
        }).when(projectOperationLogMapper).insert(any(ProjectOperationLogDO.class));
        ProjectOperationLogCreateReqDTO reqDTO = createValidReqDTOWithEmptySnapshots();

        RuntimeException exception = assertThrows(RuntimeException.class,
                () -> projectOperationLogService.createOperationLog(reqDTO));

        assertSame(mapperException, exception);
    }

    @Test
    void testCreateOperationLog_rejectsNullOperatorUserId() {
        ProjectOperationLogCreateReqDTO reqDTO = createValidReqDTOWithEmptySnapshots();
        reqDTO.setOperatorUserId(null);

        assertThrows(IllegalArgumentException.class,
                () -> projectOperationLogService.createOperationLog(reqDTO));

        verify(projectOperationLogMapper, never()).insert(any(ProjectOperationLogDO.class));
    }

    @Test
    void testCreateOperationLog_rejectsNullBeforeSnapshot() {
        ProjectOperationLogCreateReqDTO reqDTO = createValidReqDTOWithEmptySnapshots();
        reqDTO.setBeforeSnapshot(null);

        assertThrows(IllegalArgumentException.class,
                () -> projectOperationLogService.createOperationLog(reqDTO));

        verify(projectOperationLogMapper, never()).insert(any(ProjectOperationLogDO.class));
    }

    @Test
    void testCreateOperationLog_rejectsNullAfterSnapshot() {
        ProjectOperationLogCreateReqDTO reqDTO = createValidReqDTOWithEmptySnapshots();
        reqDTO.setAfterSnapshot(null);

        assertThrows(IllegalArgumentException.class,
                () -> projectOperationLogService.createOperationLog(reqDTO));

        verify(projectOperationLogMapper, never()).insert(any(ProjectOperationLogDO.class));
    }

    @Test
    void testGetOperationLogPage_filtersByProjectObjectAndBusinessId() {
        ProjectOperationLogDO first = ProjectOperationLogDO.builder().id(1L).build();
        ProjectOperationLogDO second = ProjectOperationLogDO.builder().id(2L).build();
        ProjectBaseDO project = ProjectBaseDO.builder().id(10L).build();
        project.setDeleted(false);
        when(projectBaseMapper.selectById(10L)).thenReturn(project);
        when(projectProductOutboundMapper.selectById(100L)).thenReturn(
                ProjectProductOutboundDO.builder().id(100L).projectId(10L).build());
        ProjectOperationLogPageReqVO reqVO = new ProjectOperationLogPageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(20);
        reqVO.setProjectId(10L);
        reqVO.setObjectCode("project_product_outbound");
        reqVO.setBizId(100L);
        PageResult<ProjectOperationLogDO> expected = new PageResult<>(Arrays.asList(first, second), 2L);
        when(projectOperationLogMapper.selectPage(reqVO)).thenReturn(expected);

        assertEquals(expected, projectOperationLogService.getOperationLogPage(reqVO));

        verify(projectOperationLogMapper).selectPage(reqVO);
    }

    @Test
    void testGetOperationLogPage_rejectsMissingThreeKeyBeforeQuery() {
        ProjectOperationLogPageReqVO reqVO = new ProjectOperationLogPageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(20);
        reqVO.setProjectId(10L);
        reqVO.setObjectCode("project_delivery_signoff");

        assertThrows(ServiceException.class,
                () -> projectOperationLogService.getOperationLogPage(reqVO));

        verify(projectOperationLogMapper, never()).selectPage(any(ProjectOperationLogPageReqVO.class));
    }

    @Test
    void testGetOperationLogPage_rejectsUnsupportedObjectBeforeQuery() {
        ProjectOperationLogPageReqVO reqVO = new ProjectOperationLogPageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(20);
        reqVO.setProjectId(10L);
        reqVO.setObjectCode("project");
        reqVO.setBizId(100L);

        assertThrows(ServiceException.class,
                () -> projectOperationLogService.getOperationLogPage(reqVO));

        verify(projectOperationLogMapper, never()).selectPage(any(ProjectOperationLogPageReqVO.class));
    }

    @ParameterizedTest
    @MethodSource("supportedObjectCodes")
    void testGetOperationLogPage_acceptsSupportedObjectOnlyWhenBusinessBelongsToVisibleProject(
            String objectCode) {
        ProjectBaseDO project = ProjectBaseDO.builder().id(10L).build();
        project.setDeleted(false);
        when(projectBaseMapper.selectById(10L)).thenReturn(project);
        switch (objectCode) {
            case "project_product_outbound":
                when(projectProductOutboundMapper.selectById(100L)).thenReturn(
                        ProjectProductOutboundDO.builder().id(100L).projectId(10L).build());
                break;
            case "project_delivery_signoff":
                when(projectDeliverySignoffMapper.selectById(100L)).thenReturn(
                        ProjectDeliverySignoffDO.builder().id(100L).projectId(10L).build());
                break;
            case "project_cost_apply":
                when(projectCostApplyMapper.selectById(100L)).thenReturn(
                        ProjectCostApplyDO.builder().id(100L).projectId(10L).build());
                break;
            case "project_material_requisition":
                when(projectMaterialRequisitionMapper.selectById(100L)).thenReturn(
                        ProjectMaterialRequisitionDO.builder().id(100L).projectId(10L).build());
                break;
            case "project_plan_approval":
                when(projectPlanApprovalMapper.selectById(100L)).thenReturn(
                        ProjectPlanApprovalDO.builder().id(100L).projectId(10L).build());
                break;
            case "project_work_report":
                when(projectWorkReportMapper.selectById(100L)).thenReturn(
                        ProjectWorkReportDO.builder().id(100L).projectId(10L).build());
                break;
            case "project_warranty":
                when(projectWarrantyMapper.selectById(100L)).thenReturn(
                        ProjectWarrantyDO.builder().id(100L).projectId(10L).build());
                break;
            default:
                throw new AssertionError(objectCode);
        }
        ProjectOperationLogPageReqVO reqVO = request(10L, objectCode, 100L);
        PageResult<ProjectOperationLogDO> expected = new PageResult<>(Collections.emptyList(), 0L);
        when(projectOperationLogMapper.selectPage(reqVO)).thenReturn(expected);

        assertSame(expected, projectOperationLogService.getOperationLogPage(reqVO));
        verify(projectOperationLogMapper).selectPage(reqVO);
    }

    @Test
    void testGetOperationLogPage_rejectsProjectAndContractScopes() {
        for (String objectCode : Arrays.asList("project", "project_contract")) {
            ProjectOperationLogPageReqVO reqVO = request(10L, objectCode, 100L);
            assertThrows(ServiceException.class,
                    () -> projectOperationLogService.getOperationLogPage(reqVO));
        }
        verify(projectOperationLogMapper, never()).selectPage(any(ProjectOperationLogPageReqVO.class));
    }

    @Test
    void testGetOperationLogPage_rejectsHiddenOrDeletedProjectWithoutBusinessLookup() {
        ProjectBaseDO project = ProjectBaseDO.builder().id(10L).build();
        project.setDeleted(true);
        when(projectBaseMapper.selectById(10L)).thenReturn(project);

        ServiceException exception = assertThrows(ServiceException.class,
                () -> projectOperationLogService.getOperationLogPage(request(10L,
                        "project_cost_apply", 100L)));

        assertEquals(1_050_100_000, exception.getCode());
        verify(projectOperationLogMapper, never()).selectPage(any(ProjectOperationLogPageReqVO.class));
        verify(projectCostApplyMapper, never()).selectById(any());
    }

    @Test
    void testGetOperationLogPage_rejectsCrossTenantProjectWithoutBusinessLookup() {
        when(projectBaseMapper.selectById(10L)).thenReturn(null);

        ServiceException exception = assertThrows(ServiceException.class,
                () -> projectOperationLogService.getOperationLogPage(request(10L,
                        "project_product_outbound", 100L)));

        assertEquals(1_050_100_000, exception.getCode());
        verify(projectProductOutboundMapper, never()).selectById(any());
        verify(projectOperationLogMapper, never()).selectPage(any(ProjectOperationLogPageReqVO.class));
    }

    @Test
    void testGetOperationLogPage_rejectsBusinessFromDifferentProjectWithoutLogLookup() {
        ProjectBaseDO project = ProjectBaseDO.builder().id(10L).build();
        project.setDeleted(false);
        when(projectBaseMapper.selectById(10L)).thenReturn(project);
        when(projectCostApplyMapper.selectById(100L)).thenReturn(
                ProjectCostApplyDO.builder().id(100L).projectId(11L).build());

        ServiceException exception = assertThrows(ServiceException.class,
                () -> projectOperationLogService.getOperationLogPage(request(10L,
                        "project_cost_apply", 100L)));

        assertEquals(1_050_100_000, exception.getCode());
        verify(projectOperationLogMapper, never()).selectPage(any(ProjectOperationLogPageReqVO.class));
    }

    @Test
    void testGetOperationLogPage_rejectsMissingOrDeletedBusinessWithoutLogLookup() {
        ProjectBaseDO project = ProjectBaseDO.builder().id(10L).build();
        project.setDeleted(false);
        when(projectBaseMapper.selectById(10L)).thenReturn(project);
        ProjectCostApplyDO deletedCostApply = ProjectCostApplyDO.builder().id(100L).projectId(10L).build();
        deletedCostApply.setDeleted(true);
        when(projectCostApplyMapper.selectById(100L)).thenReturn(deletedCostApply);

        ServiceException deletedException = assertThrows(ServiceException.class,
                () -> projectOperationLogService.getOperationLogPage(request(10L,
                        "project_cost_apply", 100L)));
        assertEquals(1_050_100_000, deletedException.getCode());

        when(projectCostApplyMapper.selectById(101L)).thenReturn(null);
        ServiceException missingException = assertThrows(ServiceException.class,
                () -> projectOperationLogService.getOperationLogPage(request(10L,
                        "project_cost_apply", 101L)));
        assertEquals(1_050_100_000, missingException.getCode());
        verify(projectOperationLogMapper, never()).selectPage(any(ProjectOperationLogPageReqVO.class));
    }

    @Test
    void testGetProjectOperationLogPage_returnsOnlyProjectAndAssociationActions() {
        ProjectBaseDO project = ProjectBaseDO.builder().id(10L).build();
        project.setDeleted(false);
        when(projectBaseMapper.selectById(10L)).thenReturn(project);
        PageParam pageParam = pageParam();
        PageResult<ProjectOperationLogDO> expected = new PageResult<>(Collections.emptyList(), 0L);
        when(projectOperationLogMapper.selectProjectPage(10L, pageParam)).thenReturn(expected);

        assertSame(expected, projectOperationLogService.getProjectOperationLogPage(10L, pageParam));
        verify(projectOperationLogMapper).selectProjectPage(10L, pageParam);
    }

    @Test
    void testGetProjectOperationLogPage_rejectsMissingOrDeletedProjectWithoutLogLookup() {
        when(projectBaseMapper.selectById(10L)).thenReturn(null);

        ServiceException missingException = assertThrows(ServiceException.class,
                () -> projectOperationLogService.getProjectOperationLogPage(10L, pageParam()));
        assertEquals(1_050_100_000, missingException.getCode());

        ProjectBaseDO deletedProject = ProjectBaseDO.builder().id(10L).build();
        deletedProject.setDeleted(true);
        when(projectBaseMapper.selectById(10L)).thenReturn(deletedProject);
        ServiceException deletedException = assertThrows(ServiceException.class,
                () -> projectOperationLogService.getProjectOperationLogPage(10L, pageParam()));
        assertEquals(1_050_100_000, deletedException.getCode());
        verify(projectOperationLogMapper, never()).selectProjectPage(any(Long.class), any(PageParam.class));
    }

    @Test
    void testGetContractOperationLogPage_requiresVisibleContractAndUsesContractScope() {
        ProjectContractDO contract = ProjectContractDO.builder().id(20L).build();
        contract.setDeleted(false);
        when(projectContractMapper.selectById(20L)).thenReturn(contract);
        when(projectBaseMapper.selectListByContractIds(Collections.singleton(20L)))
                .thenReturn(Collections.emptyList());
        PageParam pageParam = pageParam();
        PageResult<ProjectOperationLogDO> expected = new PageResult<>(Collections.emptyList(), 0L);
        when(projectOperationLogMapper.selectContractPage(20L, pageParam)).thenReturn(expected);

        assertSame(expected, projectOperationLogService.getContractOperationLogPage(20L, pageParam));
        verify(projectOperationLogMapper).selectContractPage(20L, pageParam);
    }

    @Test
    void testGetContractOperationLogPage_rejectsInvisibleContractWithoutLogLookup() {
        when(projectContractMapper.selectById(20L)).thenReturn(null);

        ServiceException exception = assertThrows(ServiceException.class,
                () -> projectOperationLogService.getContractOperationLogPage(20L, pageParam()));

        assertEquals(1_050_401_100, exception.getCode());
        verify(projectOperationLogMapper, never()).selectContractPage(any(Long.class), any(PageParam.class));
    }

    @Test
    void testGetContractOperationLogPage_rejectsContractWithHiddenAssociation() {
        ProjectContractDO contract = ProjectContractDO.builder().id(20L).build();
        contract.setDeleted(false);
        ProjectBaseDO hiddenProject = ProjectBaseDO.builder().id(30L).build();
        hiddenProject.setDeleted(false);
        when(projectContractMapper.selectById(20L)).thenReturn(contract);
        when(projectBaseMapper.selectListByContractIds(Collections.singleton(20L)))
                .thenReturn(Collections.emptyList(), Collections.singletonList(hiddenProject));

        ServiceException exception = assertThrows(ServiceException.class,
                () -> projectOperationLogService.getContractOperationLogPage(20L, pageParam()));

        assertEquals(1_050_401_100, exception.getCode());
        verify(projectOperationLogMapper, never()).selectContractPage(any(Long.class), any(PageParam.class));
    }

    @Test
    void testScopedReadsAreRequiredServiceContractMethods() throws NoSuchMethodException {
        assertTrue(Modifier.isAbstract(ProjectOperationLogService.class
                .getMethod("getProjectOperationLogPage", Long.class, PageParam.class).getModifiers()));
        assertTrue(Modifier.isAbstract(ProjectOperationLogService.class
                .getMethod("getContractOperationLogPage", Long.class, PageParam.class).getModifiers()));
    }

    static Stream<Arguments> supportedObjectCodes() {
        return Stream.of(
                Arguments.of("project_product_outbound"),
                Arguments.of("project_delivery_signoff"),
                Arguments.of("project_cost_apply"),
                Arguments.of("project_material_requisition"),
                Arguments.of("project_plan_approval"),
                Arguments.of("project_work_report"),
                Arguments.of("project_warranty"));
    }

    private ProjectOperationLogPageReqVO request(long projectId, String objectCode, long bizId) {
        ProjectOperationLogPageReqVO reqVO = new ProjectOperationLogPageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(20);
        reqVO.setProjectId(projectId);
        reqVO.setObjectCode(objectCode);
        reqVO.setBizId(bizId);
        return reqVO;
    }

    private PageParam pageParam() {
        PageParam pageParam = new PageParam();
        pageParam.setPageNo(1);
        pageParam.setPageSize(20);
        return pageParam;
    }

    @Test
    void testCreateContractAssociationLog_containsOnlyContractIds() {
        doAnswer(invocation -> {
            ProjectOperationLogDO log = invocation.getArgument(0);
            log.setId(201L);
            return 1;
        }).when(projectOperationLogMapper).insert(any(ProjectOperationLogDO.class));
        ProjectOperationLogCreateReqDTO reqDTO = ProjectOperationLogCreateReqDTO.builder()
                .objectCode("project_contract")
                .bizId(20L)
                .projectId(100L)
                .actionType("contract_transfer")
                .actionName("转移合同")
                .reason("合同主体调整")
                .operatorUserId(30L)
                .beforeSnapshot(Collections.<String, Object>singletonMap("contractId", 10L))
                .afterSnapshot(Collections.<String, Object>singletonMap("contractId", 20L))
                .build();

        Long logId = projectOperationLogService.createOperationLog(reqDTO);

        assertEquals(201L, logId);
        ArgumentCaptor<ProjectOperationLogDO> logCaptor = ArgumentCaptor.forClass(ProjectOperationLogDO.class);
        verify(projectOperationLogMapper).insert(logCaptor.capture());
        ProjectOperationLogDO log = logCaptor.getValue();
        assertEquals(100L, log.getProjectId());
        assertEquals(30L, log.getOperatorUserId());
        assertEquals("合同主体调整", log.getReason());
        assertEquals(Collections.singleton("contractId"), log.getBeforeSnapshot().keySet());
        assertEquals(Collections.singleton("contractId"), log.getAfterSnapshot().keySet());
        Set<String> forbidden = new java.util.HashSet<>(java.util.Arrays.asList(
                "contractAmount", "totalCostAmount", "receivedAmount", "profitAmount", "profitRate"));
        assertFalse(log.getBeforeSnapshot().keySet().stream().anyMatch(forbidden::contains));
        assertFalse(log.getAfterSnapshot().keySet().stream().anyMatch(forbidden::contains));
        assertNotNull(log.getOperateTime());
    }

    private static ProjectOperationLogCreateReqDTO createValidReqDTOWithEmptySnapshots() {
        return ProjectOperationLogCreateReqDTO.builder()
                .objectCode("project")
                .bizId(100L)
                .projectId(100L)
                .actionType("update")
                .actionName("更新项目")
                .reason("字段调整")
                .operatorUserId(30L)
                .operatorDeptId(40L)
                .beforeSnapshot(Collections.emptyMap())
                .afterSnapshot(Collections.emptyMap())
                .build();
    }

}
