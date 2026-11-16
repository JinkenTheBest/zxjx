package cn.iocoder.yudao.module.project.service.project;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectBasePageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectBaseSaveReqVO;
import cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectBaseStatusTransitionReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductInboundMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceRecordMapper;
import cn.iocoder.yudao.module.project.enums.ErrorCodeConstants;
import cn.iocoder.yudao.module.project.enums.ProjectMainStatusEnum;
import cn.iocoder.yudao.module.project.service.ai.ProjectOpenedEvent;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.lifecycle.ProjectLifecycleService;
import cn.iocoder.yudao.module.project.service.lifecycle.ProjectLifecycleServiceImpl;
import cn.iocoder.yudao.module.project.service.lifecycle.ProjectLifecycleTransitionReqDTO;
import cn.iocoder.yudao.module.project.service.lifecycle.ProjectLifecycleTransitionPolicy;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.invocation.Invocation;
import org.springframework.beans.BeanWrapper;
import org.springframework.beans.BeanWrapperImpl;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertPojoEquals;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomLongId;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomPojo;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_CODE_DUPLICATE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_DELETE_REFERENCES_EXIST;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_STATUS_PRECONDITION_FAILED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_STATUS_TRANSITION_INVALID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProjectBaseServiceImplTest extends BaseMockitoUnitTest {

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void returnToFactoryDateIsOptionalAndMappedToResponse(boolean filled) {
        ProjectBaseSaveReqVO req = new ProjectBaseSaveReqVO();
        req.setProjectType("REPAIR"); req.setProductQty(BigDecimal.ONE); req.setCustomerId(600L);
        LocalDate date = filled ? LocalDate.of(2026, 10, 9) : null;
        new BeanWrapperImpl(req).setPropertyValue("returnToFactoryDate", date);
        projectBaseService.createProject(req);
        ArgumentCaptor<ProjectBaseDO> saved = ArgumentCaptor.forClass(ProjectBaseDO.class);
        verify(projectBaseMapper).insert(saved.capture());
        assertEquals(date, new BeanWrapperImpl(saved.getValue()).getPropertyValue("returnToFactoryDate"));
        Object response = cn.iocoder.yudao.framework.common.util.object.BeanUtils.toBean(saved.getValue(),
                cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectBaseRespVO.class);
        assertEquals(date, new BeanWrapperImpl(response).getPropertyValue("returnToFactoryDate"));
    }

    @Test
    void returnToFactoryDateCanBeClearedWithoutChangingOtherUpdateStrategies() {
        ProjectBaseDO project = projectWithQuantity("1");
        new BeanWrapperImpl(project).setPropertyValue("returnToFactoryDate", LocalDate.of(2026, 10, 9));
        ProjectBaseSaveReqVO req = updateRequest(project, "1");
        new BeanWrapperImpl(req).setPropertyValue("returnToFactoryDate", null);
        when(projectBaseMapper.selectByIdForUpdate(project.getId())).thenReturn(project);
        when(projectBaseMapper.update(any(ProjectBaseDO.class), any())).thenReturn(1);
        projectBaseService.updateProject(req);
        ArgumentCaptor<com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper> update =
                ArgumentCaptor.forClass(com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper.class);
        verify(projectBaseMapper).update(any(ProjectBaseDO.class), update.capture());
        assertTrue(update.getValue().getSqlSet().contains("return_to_factory_date="));
        assertTrue(update.getValue().getParamNameValuePairs().containsValue(null));
        assertTrue(update.getValue().getSqlSegment().contains("id ="));
        assertTrue(update.getValue().getParamNameValuePairs().containsValue(project.getId()));
    }

    @Test
    void createProjectRejectsAPlannedFinishBeforeStart() {
        ProjectBaseSaveReqVO req = new ProjectBaseSaveReqVO();
        req.setProjectType("PROCESS");
        req.setProductQty(BigDecimal.ONE);
        req.setStartDate(LocalDate.of(2026, 11, 14));
        req.setPlanFinishDate(LocalDate.of(2026, 11, 13));

        ServiceException error = assertThrows(ServiceException.class, () -> projectBaseService.createProject(req));
        assertEquals("项目保存失败：计划完工日期不能早于开工日期", error.getMessage());
        verify(projectBaseMapper, never()).insert(any(ProjectBaseDO.class));
    }

    @Test
    void createProjectAllowsTheSameStartAndPlannedFinishDate() {
        ProjectBaseSaveReqVO req = new ProjectBaseSaveReqVO();
        req.setProjectType("PROCESS");
        req.setProductQty(BigDecimal.ONE);
        LocalDate date = LocalDate.of(2026, 11, 14);
        req.setStartDate(date);
        req.setPlanFinishDate(date);

        projectBaseService.createProject(req);

        ArgumentCaptor<ProjectBaseDO> saved = ArgumentCaptor.forClass(ProjectBaseDO.class);
        verify(projectBaseMapper).insert(saved.capture());
        assertEquals(date, saved.getValue().getStartDate());
        assertEquals(date, saved.getValue().getPlanFinishDate());
    }

    @Test
    void updateProjectRejectsAStartAfterTheStoredPlannedFinish() {
        ProjectBaseDO project = projectWithQuantity("1");
        project.setPlanFinishDate(LocalDate.of(2026, 11, 13));
        ProjectBaseSaveReqVO req = new ProjectBaseSaveReqVO();
        req.setId(project.getId());
        req.setProductQty(BigDecimal.ONE);
        req.setStartDate(LocalDate.of(2026, 11, 14));
        when(projectBaseMapper.selectByIdForUpdate(project.getId())).thenReturn(project);

        ServiceException error = assertThrows(ServiceException.class, () -> projectBaseService.updateProject(req));
        assertEquals("项目保存失败：计划完工日期不能早于开工日期", error.getMessage());
        verify(projectBaseMapper, never()).updateById(any(ProjectBaseDO.class));
    }

    @Test
    void updateProjectAllowsEditingARemarkOnALegacyReversedDatePair() {
        ProjectBaseDO project = projectWithQuantity("1");
        project.setStartDate(LocalDate.of(2026, 11, 14));
        project.setPlanFinishDate(LocalDate.of(2026, 11, 13));
        ProjectBaseSaveReqVO req = new ProjectBaseSaveReqVO();
        req.setId(project.getId());
        req.setProductQty(BigDecimal.ONE);
        req.setStartDate(project.getStartDate());
        req.setPlanFinishDate(project.getPlanFinishDate());
        req.setRemark("补充备注");
        when(projectBaseMapper.selectByIdForUpdate(project.getId())).thenReturn(project);

        projectBaseService.updateProject(req);

        ArgumentCaptor<ProjectBaseDO> saved = ArgumentCaptor.forClass(ProjectBaseDO.class);
        verify(projectBaseMapper).updateById(saved.capture());
        assertEquals("补充备注", saved.getValue().getRemark());
        assertEquals(project.getStartDate(), saved.getValue().getStartDate());
        assertEquals(project.getPlanFinishDate(), saved.getValue().getPlanFinishDate());
    }

    @InjectMocks
    private ProjectBaseServiceImpl projectBaseService;

    @Mock
    private cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper projectProcessTaskMapper;
    @Mock
    private ProjectBaseMapper projectBaseMapper;
    @Mock
    private ProjectAcceptanceRecordMapper projectAcceptanceRecordMapper;
    @Mock
    private ProjectProductInboundMapper projectProductInboundMapper;
    @Mock
    private ProjectReferenceGuardService projectReferenceGuardService;
    @Mock
    private ProjectCustomIndexService projectCustomIndexService;
    @Mock
    private ProjectLifecycleService projectLifecycleService;
    @Mock
    private ProjectOperationLogService projectOperationLogService;
    @Mock
    private ApplicationEventPublisher applicationEventPublisher;

    @Test
    void generatedProcessLocksQuantityBeforeProjectWrites() {
        ProjectBaseDO project = projectWithQuantity("100");
        ProjectBaseSaveReqVO request = updateRequest(project, "120");
        when(projectBaseMapper.selectByIdForUpdate(project.getId())).thenReturn(project);
        when(projectProcessTaskMapper.selectGeneratedProjectIds(Collections.singletonList(project.getId())))
                .thenReturn(Collections.singletonList(cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO.builder().projectId(project.getId()).build()));
        cn.iocoder.yudao.framework.common.exception.ServiceException error = assertThrows(
                cn.iocoder.yudao.framework.common.exception.ServiceException.class, () -> projectBaseService.updateProject(request));
        assertTrue(error.getMessage().contains("已生成工序"));
        verify(projectBaseMapper, never()).updateById(any(ProjectBaseDO.class));
    }
    @Test
    void repairCreationStartsImmediatelyWithOperationLog() {
        ProjectBaseSaveReqVO req = new ProjectBaseSaveReqVO();
        req.setProjectType("REPAIR"); req.setProductQty(BigDecimal.ONE); req.setCustomerId(600L);
        projectBaseService.createProject(req);
        ArgumentCaptor<ProjectBaseDO> project = ArgumentCaptor.forClass(ProjectBaseDO.class);
        verify(projectBaseMapper).insert(project.capture());
        assertEquals(ProjectMainStatusEnum.PRODUCING.getStatus(), project.getValue().getStatus());
        ArgumentCaptor<ProjectOperationLogCreateReqDTO> audit = ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(projectOperationLogService).createOperationLog(audit.capture());
        assertEquals("维修项目创建并开始", audit.getValue().getActionName());
        assertEquals(606L, audit.getValue().getOperatorUserId());
        assertEquals(ProjectMainStatusEnum.PRODUCING.getStatus(), audit.getValue().getAfterSnapshot().get("status"));
    }

    @Test
    void createProject_requiresCustomerSelection() {
        org.mockito.Mockito.doCallRealMethod().when(customerAssociationService).requireCustomer(null);
        ProjectBaseSaveReqVO req = new ProjectBaseSaveReqVO();
        req.setProjectName("客户关联回归");
        req.setProjectType("REPAIR");
        req.setProductQty(BigDecimal.ONE);
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> projectBaseService.createProject(req));
        verify(projectBaseMapper, never()).insert(any(ProjectBaseDO.class));
    }

    @Mock
    private cn.iocoder.yudao.module.project.service.customer.ProjectCustomerAssociationService customerAssociationService;

    @BeforeEach
    void setUpSuccessfulWrites() {
        cn.iocoder.yudao.framework.security.core.LoginUser user =
                new cn.iocoder.yudao.framework.security.core.LoginUser().setId(606L);
        org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(
                new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                        user, null, Collections.emptyList()));
        lenient().when(projectBaseMapper.insert(any(ProjectBaseDO.class))).thenReturn(1);
        lenient().when(projectBaseMapper.updateById(any(ProjectBaseDO.class))).thenReturn(1);
    }

    @org.junit.jupiter.api.AfterEach
    void clearSecurityContext() {
        org.springframework.security.core.context.SecurityContextHolder.clearContext();
    }

    @Test
    void repairCreationAuditFailureIsNotReportedAsSuccess() {
        ProjectBaseSaveReqVO req = new ProjectBaseSaveReqVO();
        req.setProjectType("REPAIR"); req.setProductQty(BigDecimal.ONE); req.setCustomerId(600L);
        doThrow(new IllegalStateException("数据库写入失败"))
                .when(projectOperationLogService).createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
        cn.iocoder.yudao.framework.common.exception.ServiceException error = assertThrows(
                cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> projectBaseService.createProject(req));
        assertTrue(error.getMessage().contains("维修项目创建失败"));
    }

    @Test
    void createAndUpdatePersistStableCustomerIdAndUseAssociationAudit() {
        ProjectBaseSaveReqVO req = new ProjectBaseSaveReqVO();
        req.setProjectType("REPAIR"); req.setProductQty(BigDecimal.ONE);
        req.setCustomerId(600L); req.setProjectCode("CUSTOMER-ID");
        cn.iocoder.yudao.module.project.dal.dataobject.customer.ProjectCustomerDO customer =
                cn.iocoder.yudao.module.project.dal.dataobject.customer.ProjectCustomerDO.builder().id(600L).build();
        when(customerAssociationService.requireCustomer(600L)).thenReturn(customer);
        projectBaseService.createProject(req);
        ArgumentCaptor<ProjectBaseDO> created = ArgumentCaptor.forClass(ProjectBaseDO.class);
        verify(projectBaseMapper).insert(created.capture());
        assertEquals(600L, created.getValue().getCustomerId());
        org.junit.jupiter.api.Assertions.assertNull(created.getValue().getCustomerName());
        req.setId(20L);
        ProjectBaseDO existing = ProjectBaseDO.builder().id(20L).customerId(500L)
                .productQty(BigDecimal.ONE).projectCode("CUSTOMER-ID").build();
        when(projectBaseMapper.selectByIdForUpdate(20L)).thenReturn(existing);
        projectBaseService.updateProject(req);
        ArgumentCaptor<ProjectBaseDO> changed = ArgumentCaptor.forClass(ProjectBaseDO.class);
        verify(projectBaseMapper).updateById(changed.capture());
        assertEquals(600L, changed.getValue().getCustomerId());
        org.junit.jupiter.api.Assertions.assertNull(changed.getValue().getCustomerName());
        InOrder order = inOrder(projectBaseMapper, customerAssociationService);
        order.verify(projectBaseMapper).selectByIdForUpdate(20L);
        order.verify(customerAssociationService).requireCustomer(600L);
        order.verify(projectBaseMapper).updateById(any(ProjectBaseDO.class));
        order.verify(customerAssociationService).recordChange(20L, 500L, customer);
    }

    @Test
    void testCreateProject_success() {
        ProjectBaseSaveReqVO createReqVO = randomPojo(ProjectBaseSaveReqVO.class, o -> {
            o.setId(null);
            o.setProjectCode("PJ-2026-001");
            setPropertyIfPresent(o, "projectType", "REPAIR");
            setPropertyIfPresent(o, "productQty", BigDecimal.ONE);
        });
        doAnswer(invocation -> {
            ProjectBaseDO project = invocation.getArgument(0);
            project.setId(100L);
            return 1;
        }).when(projectBaseMapper).insert(any(ProjectBaseDO.class));

        Long projectId = projectBaseService.createProject(createReqVO);

        assertEquals(100L, projectId);
        verify(projectBaseMapper).insert(any(ProjectBaseDO.class));
        verify(projectCustomIndexService).refreshIndex(eq("project_base"), eq(100L), eq(createReqVO.getCustomData()));
    }

    @Test
    void testCreateProject_mapsProductFields() {
        ProjectBaseSaveReqVO createReqVO = randomPojo(ProjectBaseSaveReqVO.class, o -> {
            o.setId(null);
            o.setProjectCode("PJ-PRODUCT-001");
            setPropertyIfPresent(o, "projectType", "REPAIR");
        });
        setRequiredProperty(createReqVO, "productName", "液压支架");
        setRequiredProperty(createReqVO, "specModel", "ZY6800");
        setRequiredProperty(createReqVO, "productQty", new BigDecimal("12.5000"));
        setRequiredProperty(createReqVO, "productUnit", "台");
        doAnswer(invocation -> {
            ProjectBaseDO project = invocation.getArgument(0);
            project.setId(101L);
            return 1;
        }).when(projectBaseMapper).insert(any(ProjectBaseDO.class));

        projectBaseService.createProject(createReqVO);

        ArgumentCaptor<ProjectBaseDO> captor = ArgumentCaptor.forClass(ProjectBaseDO.class);
        verify(projectBaseMapper).insert(captor.capture());
        ProjectBaseDO project = captor.getValue();
        assertEquals("液压支架", project.getProductName());
        assertEquals("ZY6800", project.getSpecModel());
        assertEquals(0, new BigDecimal("12.5000").compareTo(project.getProductQty()));
        assertEquals("台", project.getProductUnit());
    }

    @Test
    void testCreateProject_mapsProjectTypeAndIgnoresDerivedRequestFields() {
        ProjectBaseSaveReqVO createReqVO = randomPojo(ProjectBaseSaveReqVO.class, o -> {
            o.setId(null);
            o.setProjectCode("PJ-TYPE-001");
            o.setProductQty(BigDecimal.ONE);
            o.setContractAmount(new BigDecimal("100.00"));
            o.setReceivedAmount(new BigDecimal("20.00"));
            o.setTotalCostAmount(new BigDecimal("30.00"));
            o.setProfitAmount(new BigDecimal("70.00"));
            o.setProfitRate(new BigDecimal("0.7000"));
            o.setProgressPercent(new BigDecimal("25.0000"));
        });
        setRequiredProperty(createReqVO, "projectType", "REPAIR");
        doAnswer(invocation -> {
            ProjectBaseDO project = invocation.getArgument(0);
            project.setId(104L);
            return 1;
        }).when(projectBaseMapper).insert(any(ProjectBaseDO.class));

        projectBaseService.createProject(createReqVO);

        ArgumentCaptor<ProjectBaseDO> captor = ArgumentCaptor.forClass(ProjectBaseDO.class);
        verify(projectBaseMapper).insert(captor.capture());
        ProjectBaseDO project = captor.getValue();
        assertEquals("REPAIR", project.getProjectType());
        assertEquals(BigDecimal.ZERO, project.getReceivedAmount());
        assertEquals(BigDecimal.ZERO, project.getTotalCostAmount());
        assertEquals(BigDecimal.ZERO, project.getProfitAmount());
        assertEquals(new BigDecimal("0.0000"), project.getProfitRate());
        assertEquals(BigDecimal.ZERO, project.getProgressPercent());
    }

    @Test
    void testCreateProject_savesExplicitZeroContractAmount() {
        ProjectBaseSaveReqVO request = new ProjectBaseSaveReqVO();
        request.setProjectCode("PJ-ZERO-AMOUNT");
        request.setProjectType("PROCESS");
        request.setProductQty(BigDecimal.ONE);
        request.setContractAmount(new BigDecimal("0.00"));

        projectBaseService.createProject(request);

        ArgumentCaptor<ProjectBaseDO> saved = ArgumentCaptor.forClass(ProjectBaseDO.class);
        verify(projectBaseMapper).insert(saved.capture());
        assertEquals(new BigDecimal("0.00"), saved.getValue().getContractAmount());
    }

    @Test
    void testUpdateProject_contractAmountCanBeExplicitZero() {
        ProjectBaseDO project = projectWithQuantity("1");
        project.setContractAmount(new BigDecimal("150.00"));
        ProjectBaseSaveReqVO request = updateRequest(project, "1");
        request.setContractAmount(BigDecimal.ZERO);
        when(projectBaseMapper.selectByIdForUpdate(project.getId())).thenReturn(project);

        projectBaseService.updateProject(request);

        ArgumentCaptor<ProjectBaseDO> saved = ArgumentCaptor.forClass(ProjectBaseDO.class);
        verify(projectBaseMapper).updateById(saved.capture());
        assertEquals(BigDecimal.ZERO, saved.getValue().getContractAmount());
    }

    @Test
    void testUpdateProject_omittedContractAmountRetainsAmountWhenSavingDate() {
        ProjectBaseDO project = projectWithQuantity("1");
        project.setContractAmount(new BigDecimal("150.00"));
        project.setStartDate(LocalDate.of(2026, 11, 10));
        ProjectBaseSaveReqVO request = updateRequest(project, "1");
        request.setContractAmount(null);
        request.setStartDate(null);
        LocalDate newDate = LocalDate.of(2026, 11, 11);
        request.setPlanFinishDate(newDate);
        when(projectBaseMapper.selectByIdForUpdate(project.getId())).thenReturn(project);

        projectBaseService.updateProject(request);

        ArgumentCaptor<ProjectBaseDO> saved = ArgumentCaptor.forClass(ProjectBaseDO.class);
        verify(projectBaseMapper).updateById(saved.capture());
        assertEquals(project.getContractAmount(), saved.getValue().getContractAmount());
        assertEquals(newDate, saved.getValue().getPlanFinishDate());
    }

    @ParameterizedTest
    @ValueSource(strings = {"-0.01", "1.234", "10000000000000000.00"})
    void testCreateProject_rejectsInvalidContractAmount(String contractAmount) {
        ProjectBaseSaveReqVO createReqVO = randomPojo(ProjectBaseSaveReqVO.class, o -> {
            o.setId(null);
            o.setProjectCode("PJ-AMOUNT-" + contractAmount);
            o.setProductQty(BigDecimal.ONE);
            o.setContractAmount(new BigDecimal(contractAmount));
        });
        setPropertyIfPresent(createReqVO, "projectType", "REPAIR");

        assertServiceException(() -> projectBaseService.createProject(createReqVO),
                revisedErrorCode("PROJECT_CONTRACT_AMOUNT_INVALID"));

        verifyNoInteractions(projectBaseMapper, projectCustomIndexService);
    }

    @Test
    void testCreateProject_rejectsMissingProjectType() {
        ProjectBaseSaveReqVO createReqVO = randomPojo(ProjectBaseSaveReqVO.class, o -> {
            o.setId(null);
            o.setProjectCode("PJ-TYPE-MISSING");
            o.setProductQty(BigDecimal.ONE);
            o.setContractAmount(new BigDecimal("100.00"));
        });
        setRequiredProperty(createReqVO, "projectType", null);

        assertServiceException(() -> projectBaseService.createProject(createReqVO),
                revisedErrorCode("PROJECT_TYPE_INVALID"));

        verifyNoInteractions(projectBaseMapper, projectCustomIndexService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "repair", "UNKNOWN"})
    void testCreateProject_rejectsInvalidProjectType(String projectType) {
        ProjectBaseSaveReqVO createReqVO = randomPojo(ProjectBaseSaveReqVO.class, o -> {
            o.setId(null);
            o.setProjectCode("PJ-TYPE-INVALID-" + projectType.hashCode());
            o.setProductQty(BigDecimal.ONE);
            o.setContractAmount(new BigDecimal("100.00"));
        });
        setRequiredProperty(createReqVO, "projectType", projectType);

        assertServiceException(() -> projectBaseService.createProject(createReqVO),
                revisedErrorCode("PROJECT_TYPE_INVALID"));

        verifyNoInteractions(projectBaseMapper, projectCustomIndexService);
    }

    @Test
    void testUpdateProject_mapsProjectType() {
        ProjectBaseDO dbProject = projectWithQuantity("10.0000");
        setRequiredProperty(dbProject, "projectType", "REPAIR");
        ProjectBaseSaveReqVO updateReqVO = updateRequest(dbProject, "10.0000");
        setRequiredProperty(updateReqVO, "projectType", "PROCESS");
        when(projectBaseMapper.selectByIdForUpdate(eq(dbProject.getId()))).thenReturn(dbProject);

        projectBaseService.updateProject(updateReqVO);

        ArgumentCaptor<ProjectBaseDO> captor = ArgumentCaptor.forClass(ProjectBaseDO.class);
        verify(projectBaseMapper).updateById(captor.capture());
        assertEquals("PROCESS", captor.getValue().getProjectType());
    }

    @Test
    void testUpdateProject_preservesExistingProjectTypeWhenOmitted() {
        ProjectBaseDO dbProject = projectWithQuantity("10.0000");
        setRequiredProperty(dbProject, "projectType", "REPAIR");
        ProjectBaseSaveReqVO updateReqVO = updateRequest(dbProject, "10.0000");
        when(projectBaseMapper.selectByIdForUpdate(eq(dbProject.getId()))).thenReturn(dbProject);

        projectBaseService.updateProject(updateReqVO);

        ArgumentCaptor<ProjectBaseDO> captor = ArgumentCaptor.forClass(ProjectBaseDO.class);
        verify(projectBaseMapper).updateById(captor.capture());
        assertEquals("REPAIR", captor.getValue().getProjectType());
    }

    @Test
    void testCreateProject_processForcesOpenedStatus() {
        ProjectBaseSaveReqVO createReqVO = randomPojo(ProjectBaseSaveReqVO.class, o -> {
            o.setId(null);
            o.setProjectCode("PJ-STATUS-001");
            setPropertyIfPresent(o, "projectType", "PROCESS");
            o.setStatus(ProjectMainStatusEnum.COMPLETED.getStatus());
            o.setProductQty(BigDecimal.ONE);
        });
        doAnswer(invocation -> {
            ProjectBaseDO project = invocation.getArgument(0);
            project.setId(102L);
            return 1;
        }).when(projectBaseMapper).insert(any(ProjectBaseDO.class));

        projectBaseService.createProject(createReqVO);

        ArgumentCaptor<ProjectBaseDO> captor = ArgumentCaptor.forClass(ProjectBaseDO.class);
        verify(projectBaseMapper).insert(captor.capture());
        assertEquals(ProjectMainStatusEnum.OPENED.getStatus(), captor.getValue().getStatus());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testCreateProject_unexpectedInsertRowsFailsBeforeIndexRefresh(int affectedRows) {
        ProjectBaseSaveReqVO createReqVO = randomPojo(ProjectBaseSaveReqVO.class, o -> {
            o.setId(null);
            o.setProjectCode("PJ-INSERT-ROWS");
            setPropertyIfPresent(o, "projectType", "REPAIR");
            o.setProductQty(BigDecimal.ONE);
        });
        doAnswer(invocation -> {
            ProjectBaseDO project = invocation.getArgument(0);
            project.setId(103L);
            return affectedRows;
        }).when(projectBaseMapper).insert(any(ProjectBaseDO.class));

        assertThrows(IllegalStateException.class, () -> projectBaseService.createProject(createReqVO));

        verify(projectCustomIndexService, never()).refreshIndex(any(), any(), any());
    }

    @Test
    void testCreateProject_rejectsMissingProductQtyAtServiceBoundary() {
        assertInvalidProductQty(null);
    }

    @Test
    void testCreateProject_rejectsZeroProductQtyAtServiceBoundary() {
        assertInvalidProductQty(BigDecimal.ZERO);
    }

    @Test
    void testCreateProject_rejectsNegativeProductQtyAtServiceBoundary() {
        assertInvalidProductQty(new BigDecimal("-0.0001"));
    }

    @Test
    void testUpdateProject_rejectsMissingProductQtyAtServiceBoundary() {
        assertInvalidUpdateProductQty(null);
    }

    @Test
    void testUpdateProject_rejectsZeroProductQtyAtServiceBoundary() {
        assertInvalidUpdateProductQty(BigDecimal.ZERO);
    }

    @Test
    void testUpdateProject_rejectsNegativeProductQtyAtServiceBoundary() {
        assertInvalidUpdateProductQty(new BigDecimal("-0.0001"));
    }

    @Test
    void testCreateProject_projectCodeDuplicate() {
        ProjectBaseSaveReqVO createReqVO = randomPojo(ProjectBaseSaveReqVO.class, o -> {
            o.setId(null);
            o.setProjectCode("PJ-DUP");
            setPropertyIfPresent(o, "projectType", "REPAIR");
            setPropertyIfPresent(o, "productQty", BigDecimal.ONE);
        });
        when(projectBaseMapper.selectByProjectCode(eq("PJ-DUP"))).thenReturn(new ProjectBaseDO());

        assertServiceException(() -> projectBaseService.createProject(createReqVO), PROJECT_CODE_DUPLICATE);
    }

    @Test
    void testCreateProject_generatesUuidProjectCodeWhenBlank() {
        ProjectBaseSaveReqVO createReqVO = randomPojo(ProjectBaseSaveReqVO.class, o -> {
            o.setId(null);
            o.setProjectCode(" ");
            setPropertyIfPresent(o, "projectType", "REPAIR");
            setPropertyIfPresent(o, "productQty", BigDecimal.ONE);
        });
        doAnswer(invocation -> {
            ProjectBaseDO project = invocation.getArgument(0);
            project.setId(100L);
            return 1;
        }).when(projectBaseMapper).insert(any(ProjectBaseDO.class));

        Long projectId = projectBaseService.createProject(createReqVO);

        assertEquals(100L, projectId);
        ArgumentCaptor<ProjectBaseDO> projectCaptor = ArgumentCaptor.forClass(ProjectBaseDO.class);
        verify(projectBaseMapper).insert(projectCaptor.capture());
        String generatedCode = projectCaptor.getValue().getProjectCode();
        assertNotNull(generatedCode);
        assertDoesNotThrow(() -> UUID.fromString(generatedCode));
        verify(projectBaseMapper).selectByProjectCode(eq(generatedCode));
    }

    @Test
    void testUpdateProject_success() {
        ProjectBaseDO dbProject = randomPojo(ProjectBaseDO.class, o -> {
            o.setId(10L);
            o.setProjectCode("PJ-OLD");
            o.setProductQty(BigDecimal.ONE);
        });
        ProjectBaseSaveReqVO updateReqVO = randomPojo(ProjectBaseSaveReqVO.class, o -> {
            o.setId(dbProject.getId());
            o.setProjectCode("PJ-NEW");
            setPropertyIfPresent(o, "projectType", null);
            setPropertyIfPresent(o, "productQty", BigDecimal.ONE);
        });
        stubExistingProjectLookup(dbProject);

        projectBaseService.updateProject(updateReqVO);

        verify(projectBaseMapper).updateById(any(ProjectBaseDO.class));
        verify(projectCustomIndexService).refreshIndex(eq("project_base"), eq(10L), eq(updateReqVO.getCustomData()));
    }

    @Test
    void testUpdateProject_notExists() {
        ProjectBaseSaveReqVO updateReqVO = randomPojo(ProjectBaseSaveReqVO.class, o -> {
            o.setId(randomLongId());
            setPropertyIfPresent(o, "projectType", null);
            setPropertyIfPresent(o, "productQty", BigDecimal.ONE);
        });

        assertServiceException(() -> projectBaseService.updateProject(updateReqVO), PROJECT_NOT_EXISTS);
    }

    @Test
    void testUpdateProject_projectCodeDuplicate() {
        ProjectBaseDO dbProject = randomPojo(ProjectBaseDO.class, o -> {
            o.setId(10L);
            o.setProjectCode("PJ-OLD");
            o.setProductQty(BigDecimal.ONE);
        });
        ProjectBaseDO duplicateProject = randomPojo(ProjectBaseDO.class, o -> {
            o.setId(20L);
            o.setProjectCode("PJ-DUP");
        });
        ProjectBaseSaveReqVO updateReqVO = randomPojo(ProjectBaseSaveReqVO.class, o -> {
            o.setId(dbProject.getId());
            o.setProjectCode("PJ-DUP");
            setPropertyIfPresent(o, "projectType", null);
            setPropertyIfPresent(o, "productQty", BigDecimal.ONE);
        });
        stubExistingProjectLookup(dbProject);
        when(projectBaseMapper.selectByProjectCode(eq("PJ-DUP"))).thenReturn(duplicateProject);

        assertServiceException(() -> projectBaseService.updateProject(updateReqVO), PROJECT_CODE_DUPLICATE);
    }

    @Test
    void testUpdateProject_keepExistingProjectCodeWhenBlank() {
        ProjectBaseDO dbProject = randomPojo(ProjectBaseDO.class, o -> {
            o.setId(10L);
            o.setProjectCode("PJ-OLD");
            o.setProductQty(BigDecimal.ONE);
        });
        ProjectBaseSaveReqVO updateReqVO = randomPojo(ProjectBaseSaveReqVO.class, o -> {
            o.setId(dbProject.getId());
            o.setProjectCode(" ");
            setPropertyIfPresent(o, "projectType", null);
            setPropertyIfPresent(o, "productQty", BigDecimal.ONE);
        });
        stubExistingProjectLookup(dbProject);

        projectBaseService.updateProject(updateReqVO);

        ArgumentCaptor<ProjectBaseDO> projectCaptor = ArgumentCaptor.forClass(ProjectBaseDO.class);
        verify(projectBaseMapper).updateById(projectCaptor.capture());
        assertEquals("PJ-OLD", projectCaptor.getValue().getProjectCode());
    }

    @Test
    void testUpdateProject_preservesStatus() {
        ProjectBaseDO dbProject = randomPojo(ProjectBaseDO.class, o -> {
            o.setId(10L);
            o.setProjectCode("PJ-OLD");
            o.setStatus("opened");
            o.setProductQty(BigDecimal.ONE);
        });
        ProjectBaseSaveReqVO updateReqVO = randomPojo(ProjectBaseSaveReqVO.class, o -> {
            o.setId(dbProject.getId());
            o.setProjectCode("PJ-OLD");
            o.setStatus("completed");
            setPropertyIfPresent(o, "projectType", null);
            setPropertyIfPresent(o, "productQty", BigDecimal.ONE);
        });
        stubExistingProjectLookup(dbProject);

        projectBaseService.updateProject(updateReqVO);

        ArgumentCaptor<ProjectBaseDO> projectCaptor = ArgumentCaptor.forClass(ProjectBaseDO.class);
        verify(projectBaseMapper).updateById(projectCaptor.capture());
        assertEquals("opened", projectCaptor.getValue().getStatus());
    }

    @Test
    void testUpdateProject_preservesFinancialAndProgressDerivedFields() {
        ProjectBaseDO dbProject = randomPojo(ProjectBaseDO.class, o -> {
            o.setId(10L);
            o.setProjectCode("PJ-DERIVED");
            o.setStatus(ProjectMainStatusEnum.OPENED.getStatus());
            o.setProductQty(BigDecimal.ONE);
            o.setContractAmount(new BigDecimal("1000.00"));
            o.setReceivedAmount(new BigDecimal("100.00"));
            o.setTotalCostAmount(new BigDecimal("200.00"));
            o.setProfitAmount(new BigDecimal("800.00"));
            o.setProfitRate(new BigDecimal("0.8000"));
            o.setProgressPercent(new BigDecimal("25.0000"));
        });
        ProjectBaseSaveReqVO updateReqVO = randomPojo(ProjectBaseSaveReqVO.class, o -> {
            o.setId(10L);
            o.setProjectCode("PJ-DERIVED");
            setPropertyIfPresent(o, "projectType", null);
            o.setProductQty(BigDecimal.ONE);
            o.setContractAmount(new BigDecimal("1200.00"));
            o.setReceivedAmount(new BigDecimal("999.00"));
            o.setTotalCostAmount(new BigDecimal("999.00"));
            o.setProfitAmount(new BigDecimal("999.00"));
            o.setProfitRate(new BigDecimal("0.9999"));
            o.setProgressPercent(new BigDecimal("99.0000"));
        });
        stubExistingProjectLookup(dbProject);

        projectBaseService.updateProject(updateReqVO);

        ArgumentCaptor<ProjectBaseDO> captor = ArgumentCaptor.forClass(ProjectBaseDO.class);
        verify(projectBaseMapper).updateById(captor.capture());
        ProjectBaseDO update = captor.getValue();
        assertEquals(0, updateReqVO.getContractAmount().compareTo(update.getContractAmount()));
        assertEquals(0, dbProject.getReceivedAmount().compareTo(update.getReceivedAmount()));
        assertEquals(0, dbProject.getTotalCostAmount().compareTo(update.getTotalCostAmount()));
        assertEquals(new BigDecimal("-100.00"), update.getProfitAmount());
        assertEquals(new BigDecimal("-1.0000"), update.getProfitRate());
        assertEquals(0, dbProject.getProgressPercent().compareTo(update.getProgressPercent()));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void testUpdateProject_unexpectedUpdateRowsFailsBeforeIndexRefresh(int affectedRows) {
        ProjectBaseDO dbProject = projectWithQuantity("10.0000");
        ProjectBaseSaveReqVO updateReqVO = updateRequest(dbProject, "10.0000");
        stubExistingProjectLookup(dbProject);
        when(projectBaseMapper.updateById(any(ProjectBaseDO.class))).thenReturn(affectedRows);

        assertThrows(IllegalStateException.class, () -> projectBaseService.updateProject(updateReqVO));

        verify(projectCustomIndexService, never()).refreshIndex(any(), any(), any());
    }

    @Test
    void testUpdateProject_locksBeforeCheckingFactsAndAllowsChangeWithoutFacts() {
        ProjectBaseDO dbProject = projectWithQuantity("10.0000");
        ProjectBaseSaveReqVO updateReqVO = updateRequest(dbProject, "11.0000");
        stubRequiredMethod(projectBaseMapper, "selectByIdForUpdate", dbProject, dbProject.getId());
        stubRequiredMethod(projectAcceptanceRecordMapper, "existsByProjectId", false, dbProject.getId());
        stubRequiredMethod(projectProductInboundMapper, "existsByProjectId", false, dbProject.getId());

        projectBaseService.updateProject(updateReqVO);

        assertInvocationBefore(projectBaseMapper, "selectByIdForUpdate",
                projectAcceptanceRecordMapper, "existsByProjectId");
        assertInvocationBefore(projectAcceptanceRecordMapper, "existsByProjectId",
                projectProductInboundMapper, "existsByProjectId");
        assertInvocationBefore(projectProductInboundMapper, "existsByProjectId",
                projectBaseMapper, "updateById");
    }

    @Test
    void testUpdateProject_rejectsQuantityIncreaseAfterAcceptanceFact() {
        assertQuantityChangeForbidden("11.0000", true, false);
    }

    @Test
    void testUpdateProject_rejectsQuantityDecreaseAfterAcceptanceFact() {
        assertQuantityChangeForbidden("9.0000", true, false);
    }

    @Test
    void testUpdateProject_rejectsQuantityIncreaseAfterInboundFact() {
        assertQuantityChangeForbidden("11.0000", false, true);
    }

    @Test
    void testUpdateProject_rejectsQuantityDecreaseAfterInboundFact() {
        assertQuantityChangeForbidden("9.0000", false, true);
    }

    @Test
    void testUpdateProject_allowsNumericallyUnchangedQuantityWithoutFactQueries() {
        ProjectBaseDO dbProject = projectWithQuantity("10.0");
        ProjectBaseSaveReqVO updateReqVO = updateRequest(dbProject, "10.0000");
        stubRequiredMethod(projectBaseMapper, "selectByIdForUpdate", dbProject, dbProject.getId());

        projectBaseService.updateProject(updateReqVO);

        assertTrue(mockingDetails(projectAcceptanceRecordMapper).getInvocations().isEmpty());
        assertTrue(mockingDetails(projectProductInboundMapper).getInvocations().isEmpty());
        verify(projectBaseMapper).updateById(any(ProjectBaseDO.class));
    }

    @Test
    void testTransitionProject_delegatesToLifecycleService() {
        ProjectBaseStatusTransitionReqVO reqVO = new ProjectBaseStatusTransitionReqVO();
        reqVO.setId(100L);
        reqVO.setTargetStatus("opened");
        reqVO.setActionType("open");
        reqVO.setActionName("开单");
        reqVO.setReason("客户确认开单");
        reqVO.setRemark("状态动作入口");

        projectBaseService.transitionProject(10L, 20L, reqVO);

        ArgumentCaptor<ProjectLifecycleTransitionReqDTO> captor =
                ArgumentCaptor.forClass(ProjectLifecycleTransitionReqDTO.class);
        verify(projectLifecycleService).transition(captor.capture());
        ProjectLifecycleTransitionReqDTO transitionReqDTO = captor.getValue();
        assertEquals(100L, transitionReqDTO.getProjectId());
        assertEquals("opened", transitionReqDTO.getTargetStatus());
        assertEquals("open", transitionReqDTO.getActionType());
        assertEquals("开单", transitionReqDTO.getActionName());
        assertEquals("客户确认开单", transitionReqDTO.getReason());
        assertEquals(10L, transitionReqDTO.getOperatorUserId());
        assertEquals(20L, transitionReqDTO.getOperatorDeptId());
        assertEquals("状态动作入口", transitionReqDTO.getRemark());
        ArgumentCaptor<ProjectOpenedEvent> eventCaptor = ArgumentCaptor.forClass(ProjectOpenedEvent.class);
        verify(applicationEventPublisher).publishEvent(eventCaptor.capture());
        assertEquals(100L, eventCaptor.getValue().getProjectId());
    }

    @Test
    void testTransitionProject_nonOpenTransitionDoesNotPublishProjectOpenedEvent() {
        ProjectBaseStatusTransitionReqVO reqVO = transitionRequest("状态流转");
        reqVO.setTargetStatus(ProjectMainStatusEnum.COMPLETED.getStatus());
        reqVO.setActionType("complete");

        projectBaseService.transitionProject(10L, 20L, reqVO);

        verify(applicationEventPublisher, never()).publishEvent(any(ProjectOpenedEvent.class));
    }

    @Test
    void testTransitionProject_openFailureDoesNotPublishProjectOpenedEvent() {
        ProjectBaseStatusTransitionReqVO reqVO = transitionRequest("开单失败");
        doThrow(new IllegalStateException("transition failed"))
                .when(projectLifecycleService).transition(any(ProjectLifecycleTransitionReqDTO.class));

        assertThrows(IllegalStateException.class,
                () -> projectBaseService.transitionProject(10L, 20L, reqVO));

        verify(applicationEventPublisher, never()).publishEvent(any(ProjectOpenedEvent.class));
    }

    @Test
    void testTransitionProject_nullOperatorFailsBeforeLifecycleLookupAndSideEffects() {
        ProjectBaseStatusTransitionReqVO reqVO = transitionRequest("状态流转");

        assertThrows(IllegalArgumentException.class,
                () -> projectBaseService.transitionProject(null, 20L, reqVO));

        verifyNoInteractions(projectBaseMapper, projectAcceptanceRecordMapper, projectProductInboundMapper,
                projectCustomIndexService, projectLifecycleService, projectOperationLogService,
                applicationEventPublisher);
    }

    @Test
    void testTransitionProject_allowsOptionalReasonUpToFiveHundredCharacters() {
        ProjectBaseStatusTransitionReqVO noReasonReqVO = transitionRequest(null);
        String boundaryReason = String.join("", Collections.nCopies(500, "因"));
        ProjectBaseStatusTransitionReqVO boundaryReqVO = transitionRequest(boundaryReason);

        projectBaseService.transitionProject(10L, 20L, noReasonReqVO);
        projectBaseService.transitionProject(10L, 20L, boundaryReqVO);

        ArgumentCaptor<ProjectLifecycleTransitionReqDTO> captor =
                ArgumentCaptor.forClass(ProjectLifecycleTransitionReqDTO.class);
        verify(projectLifecycleService, org.mockito.Mockito.times(2)).transition(captor.capture());
        assertEquals(null, captor.getAllValues().get(0).getReason());
        assertEquals(boundaryReason, captor.getAllValues().get(1).getReason());
    }

    @Test
    void testTransitionProject_allowsTrimmedFiveHundredSupplementaryCodePoints() {
        String boundaryText = supplementaryPlaneText(500);
        ProjectBaseStatusTransitionReqVO reqVO = transitionRequest("  " + boundaryText + "  ");
        reqVO.setRemark("  " + boundaryText + "  ");

        projectBaseService.transitionProject(10L, 20L, reqVO);

        ArgumentCaptor<ProjectLifecycleTransitionReqDTO> captor =
                ArgumentCaptor.forClass(ProjectLifecycleTransitionReqDTO.class);
        verify(projectLifecycleService).transition(captor.capture());
        assertEquals(boundaryText, captor.getValue().getReason());
        assertEquals(boundaryText, captor.getValue().getRemark());
    }

    @Test
    void testTransitionProject_allowsTerminalReasonWithFiveHundredSupplementaryCodePoints() {
        String boundaryReason = supplementaryPlaneText(500);
        ProjectBaseStatusTransitionReqVO reqVO = transitionRequest("  " + boundaryReason + "  ");
        reqVO.setTargetStatus(ProjectMainStatusEnum.CANCELLED.getStatus());

        projectBaseService.transitionProject(10L, 20L, reqVO);

        ArgumentCaptor<ProjectLifecycleTransitionReqDTO> captor =
                ArgumentCaptor.forClass(ProjectLifecycleTransitionReqDTO.class);
        verify(projectLifecycleService).transition(captor.capture());
        assertEquals(boundaryReason, captor.getValue().getReason());
    }

    @Test
    void testTransitionProject_trimsEdgesWithoutRemovingInternalWhitespace() {
        ProjectBaseStatusTransitionReqVO reqVO = transitionRequest("  原因 A  ");
        reqVO.setRemark("  备注 B  ");

        projectBaseService.transitionProject(10L, 20L, reqVO);

        ArgumentCaptor<ProjectLifecycleTransitionReqDTO> captor =
                ArgumentCaptor.forClass(ProjectLifecycleTransitionReqDTO.class);
        verify(projectLifecycleService).transition(captor.capture());
        assertEquals("原因 A", captor.getValue().getReason());
        assertEquals("备注 B", captor.getValue().getRemark());
    }

    @Test
    void testTransitionProject_rejectsFiveHundredOneSupplementaryReasonBeforeLifecycleLookup() {
        ProjectBaseStatusTransitionReqVO reqVO = transitionRequest(supplementaryPlaneText(501));

        assertServiceException(() -> projectBaseService.transitionProject(10L, 20L, reqVO),
                PROJECT_STATUS_PRECONDITION_FAILED);

        verify(projectLifecycleService, never()).transition(any(ProjectLifecycleTransitionReqDTO.class));
    }

    @Test
    void testTransitionProject_rejectsFiveHundredOneSupplementaryRemarkBeforeLifecycleLookup() {
        ProjectBaseStatusTransitionReqVO reqVO = transitionRequest("状态流转");
        reqVO.setRemark(supplementaryPlaneText(501));

        assertServiceException(() -> projectBaseService.transitionProject(10L, 20L, reqVO),
                PROJECT_STATUS_PRECONDITION_FAILED);

        verify(projectLifecycleService, never()).transition(any(ProjectLifecycleTransitionReqDTO.class));
    }

    @Test
    void testTransitionProject_rejectsReasonOverFiveHundredCharactersBeforeLifecycleLookup() {
        String reason = String.join("", Collections.nCopies(501, "因"));
        ProjectBaseStatusTransitionReqVO reqVO = transitionRequest(reason);

        assertServiceException(() -> projectBaseService.transitionProject(10L, 20L, reqVO),
                PROJECT_STATUS_PRECONDITION_FAILED);

        verify(projectLifecycleService, never()).transition(any(ProjectLifecycleTransitionReqDTO.class));
    }

    @Test
    void testTransitionProject_rejectsBlankReasonForCancelledAndVoidedBeforeLifecycleLookup() {
        ProjectBaseStatusTransitionReqVO cancelledReqVO = transitionRequest("  ");
        cancelledReqVO.setTargetStatus(ProjectMainStatusEnum.CANCELLED.getStatus());
        ProjectBaseStatusTransitionReqVO voidedReqVO = transitionRequest(null);
        voidedReqVO.setTargetStatus(ProjectMainStatusEnum.VOIDED.getStatus());

        assertServiceException(() -> projectBaseService.transitionProject(10L, 20L, cancelledReqVO),
                PROJECT_STATUS_PRECONDITION_FAILED);
        assertServiceException(() -> projectBaseService.transitionProject(10L, 20L, voidedReqVO),
                PROJECT_STATUS_PRECONDITION_FAILED);

        verify(projectLifecycleService, never()).transition(any(ProjectLifecycleTransitionReqDTO.class));
    }

    @Test
    void testTransitionProject_rejectsRemarkOverFiveHundredCharactersBeforeLifecycleLookup() {
        ProjectBaseStatusTransitionReqVO reqVO = transitionRequest("状态流转");
        reqVO.setRemark(String.join("", Collections.nCopies(501, "注")));

        assertServiceException(() -> projectBaseService.transitionProject(10L, 20L, reqVO),
                PROJECT_STATUS_PRECONDITION_FAILED);

        verify(projectLifecycleService, never()).transition(any(ProjectLifecycleTransitionReqDTO.class));
    }

    @Test
    void testTransitionProject_successWritesCompleteProjectSnapshotsAndOperator() {
        ProjectBaseDO project = ProjectBaseDO.builder()
                .id(100L)
                .projectCode("PJ-001")
                .projectName("测试项目")
                .status(ProjectMainStatusEnum.DRAFT.getStatus())
                .build();
        when(projectBaseMapper.selectByIdForUpdate(eq(100L))).thenReturn(project);
        when(projectBaseMapper.updateById(any(ProjectBaseDO.class))).thenReturn(1);
        ProjectLifecycleTransitionReqDTO reqDTO = ProjectLifecycleTransitionReqDTO.builder()
                .projectId(100L)
                .targetStatus(ProjectMainStatusEnum.OPENED.getStatus())
                .actionType("open")
                .actionName("开单")
                .reason("客户确认开单")
                .operatorUserId(10L)
                .operatorDeptId(20L)
                .remark("主流程状态流转")
                .build();

        newRealLifecycleService().transition(reqDTO);

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> captor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        verify(projectOperationLogService).createOperationLog(captor.capture());
        ProjectOperationLogCreateReqDTO log = captor.getValue();
        assertEquals("project", log.getObjectCode());
        assertEquals(100L, log.getBizId());
        assertEquals(100L, log.getProjectId());
        assertEquals("open", log.getActionType());
        assertEquals("开单", log.getActionName());
        assertEquals("客户确认开单", log.getReason());
        assertEquals(10L, log.getOperatorUserId());
        assertEquals(20L, log.getOperatorDeptId());
        assertEquals("主流程状态流转", log.getRemark());
        assertEquals(4, log.getBeforeSnapshot().size());
        assertEquals(100L, log.getBeforeSnapshot().get("id"));
        assertEquals("PJ-001", log.getBeforeSnapshot().get("projectCode"));
        assertEquals("测试项目", log.getBeforeSnapshot().get("projectName"));
        assertEquals(ProjectMainStatusEnum.DRAFT.getStatus(), log.getBeforeSnapshot().get("status"));
        assertEquals(4, log.getAfterSnapshot().size());
        assertEquals(100L, log.getAfterSnapshot().get("id"));
        assertEquals("PJ-001", log.getAfterSnapshot().get("projectCode"));
        assertEquals("测试项目", log.getAfterSnapshot().get("projectName"));
        assertEquals(ProjectMainStatusEnum.OPENED.getStatus(), log.getAfterSnapshot().get("status"));
    }

    @Test
    void testTransitionProject_sameStatusRemainsNoOpWithoutSuccessLog() {
        ProjectBaseDO project = ProjectBaseDO.builder()
                .id(100L)
                .status(ProjectMainStatusEnum.OPENED.getStatus())
                .build();
        when(projectBaseMapper.selectByIdForUpdate(eq(100L))).thenReturn(project);
        ProjectLifecycleTransitionReqDTO reqDTO = ProjectLifecycleTransitionReqDTO.builder()
                .projectId(100L)
                .targetStatus(ProjectMainStatusEnum.OPENED.getStatus())
                .operatorUserId(10L)
                .build();

        assertServiceException(() -> newRealLifecycleService().transition(reqDTO),
                PROJECT_STATUS_TRANSITION_INVALID);

        verify(projectBaseMapper, never()).updateById(any(ProjectBaseDO.class));
        verify(projectOperationLogService, never())
                .createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "pending_dispatch", "dispatched", "producing", "pending_acceptance", "reworking",
            "pending_inbound", "partial_inbound", "pending_outbound", "partial_outbound", "delivered", "warranty"
    })
    void testTransitionProject_rejectsManualFactDrivenTarget(String targetStatus) {
        assertManualFactDrivenTransitionRejected(targetStatus);
    }

    @Test
    void testDeleteProject_nullOperatorFailsBeforeLookupAndSideEffects() {
        assertThrows(IllegalArgumentException.class,
                () -> projectBaseService.deleteProject(100L, null));

        verifyNoInteractions(projectBaseMapper, projectAcceptanceRecordMapper, projectProductInboundMapper,
                projectReferenceGuardService,
                projectCustomIndexService, projectLifecycleService, projectOperationLogService);
    }

    @Test
    void testDeleteProject_success() {
        Long id = 100L;
        Long operatorUserId = 30L;
        ProjectBaseDO project = ProjectBaseDO.builder()
                .id(id)
                .projectCode("PJ-DELETE")
                .projectName("待删除项目")
                .customerName("测试客户")
                .contactNo("13800000000")
                .orderDate(LocalDate.of(2026, 7, 1))
                .productName("液压支架")
                .specModel("ZY6800")
                .productQty(new BigDecimal("10.0000"))
                .productUnit("台")
                .parentProjectId(80L)
                .sourceProjectId(90L)
                .contractId(200L)
                .ownerUserId(10L)
                .ownerDeptId(20L)
                .status(ProjectMainStatusEnum.DRAFT.getStatus())
                .acceptanceStatus("pending")
                .contractAmount(new BigDecimal("100000.00"))
                .receivedAmount(new BigDecimal("30000.00"))
                .totalCostAmount(new BigDecimal("20000.00"))
                .profitAmount(new BigDecimal("80000.00"))
                .profitRate(new BigDecimal("0.8000"))
                .progressPercent(new BigDecimal("25.00"))
                .startDate(LocalDate.of(2026, 7, 2))
                .planFinishDate(LocalDate.of(2026, 8, 31))
                .finishDate(LocalDate.of(2026, 8, 20))
                .warrantyStartDate(LocalDate.of(2026, 8, 21))
                .warrantyEndDate(LocalDate.of(2027, 8, 20))
                .customData(Collections.singletonMap("priority", "high"))
                .remark("完整删除快照")
                .build();
        when(projectBaseMapper.selectByIdForUpdate(eq(id))).thenReturn(project);
        when(projectBaseMapper.deleteById(eq(id))).thenReturn(1);

        projectBaseService.deleteProject(id, operatorUserId);

        ArgumentCaptor<ProjectOperationLogCreateReqDTO> logCaptor =
                ArgumentCaptor.forClass(ProjectOperationLogCreateReqDTO.class);
        InOrder order = inOrder(projectBaseMapper, projectReferenceGuardService,
                projectCustomIndexService, projectOperationLogService);
        order.verify(projectBaseMapper).selectByIdForUpdate(eq(id));
        order.verify(projectReferenceGuardService).hasBlockingReference(eq(id));
        order.verify(projectBaseMapper).deleteById(eq(id));
        order.verify(projectCustomIndexService).deleteIndex(eq("project_base"), eq(id));
        order.verify(projectOperationLogService).createOperationLog(logCaptor.capture());
        verify(projectBaseMapper, never()).selectById(eq(id));

        ProjectOperationLogCreateReqDTO log = logCaptor.getValue();
        assertEquals("project", log.getObjectCode());
        assertEquals(id, log.getBizId());
        assertEquals(id, log.getProjectId());
        assertEquals("project_delete", log.getActionType());
        assertEquals("删除项目", log.getActionName());
        assertEquals(operatorUserId, log.getOperatorUserId());
        assertSnapshotContains(projectSnapshot(project), log.getBeforeSnapshot());
        assertEquals(Collections.singletonMap("deleted", true), log.getAfterSnapshot());
    }

    @Test
    void testDeleteProject_rejectsProjectWithBusinessReferenceBeforeWrites() {
        Long id = 100L;
        ProjectBaseDO project = ProjectBaseDO.builder().id(id).projectCode("PJ-REFERENCED").build();
        when(projectBaseMapper.selectByIdForUpdate(eq(id))).thenReturn(project);
        when(projectReferenceGuardService.hasBlockingReference(eq(id))).thenReturn(true);

        assertServiceException(() -> projectBaseService.deleteProject(id, 30L),
                PROJECT_DELETE_REFERENCES_EXIST);

        verify(projectReferenceGuardService).hasBlockingReference(eq(id));
        verify(projectBaseMapper, never()).deleteById(any(Long.class));
        verify(projectCustomIndexService, never()).deleteIndex(any(), any());
        verify(projectOperationLogService, never())
                .createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testDeleteProject_referenceQueryFailureIsPropagatedBeforeWrites() {
        Long id = 100L;
        when(projectBaseMapper.selectByIdForUpdate(eq(id))).thenReturn(
                ProjectBaseDO.builder().id(id).projectCode("PJ-REFERENCE-QUERY-FAILURE").build());
        RuntimeException queryFailure = new RuntimeException("reference query failed");
        when(projectReferenceGuardService.hasBlockingReference(eq(id))).thenThrow(queryFailure);

        RuntimeException actual = assertThrows(RuntimeException.class,
                () -> projectBaseService.deleteProject(id, 30L));

        assertEquals(queryFailure, actual);
        verify(projectBaseMapper, never()).deleteById(any(Long.class));
        verify(projectCustomIndexService, never()).deleteIndex(any(), any());
        verify(projectOperationLogService, never())
                .createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testDeleteProject_notExists() {
        Long id = randomLongId();

        assertServiceException(() -> projectBaseService.deleteProject(id, 30L), PROJECT_NOT_EXISTS);

        verify(projectBaseMapper, never()).deleteById(any(Long.class));
        verify(projectCustomIndexService, never()).deleteIndex(any(), any());
        verify(projectOperationLogService, never())
                .createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testDeleteProject_zeroAffectedRowsFailsWithoutSuccessLog() {
        Long id = 100L;
        when(projectBaseMapper.selectByIdForUpdate(eq(id))).thenReturn(ProjectBaseDO.builder()
                .id(id)
                .projectCode("PJ-DELETE")
                .build());
        when(projectBaseMapper.deleteById(eq(id))).thenReturn(0);

        assertServiceException(() -> projectBaseService.deleteProject(id, 30L), PROJECT_NOT_EXISTS);

        verify(projectBaseMapper).deleteById(eq(id));
        verify(projectCustomIndexService, never()).deleteIndex(any(), any());
        verify(projectOperationLogService, never())
                .createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testDeleteProject_moreThanOneAffectedRowFailsWithoutSuccessLog() {
        Long id = 100L;
        when(projectBaseMapper.selectByIdForUpdate(eq(id))).thenReturn(ProjectBaseDO.builder()
                .id(id)
                .projectCode("PJ-DELETE")
                .build());
        when(projectBaseMapper.deleteById(eq(id))).thenReturn(2);

        assertServiceException(() -> projectBaseService.deleteProject(id, 30L), PROJECT_NOT_EXISTS);

        verify(projectBaseMapper).deleteById(eq(id));
        verify(projectCustomIndexService, never()).deleteIndex(any(), any());
        verify(projectOperationLogService, never())
                .createOperationLog(any(ProjectOperationLogCreateReqDTO.class));
    }

    @Test
    void testGetProjectPage() {
        ProjectBasePageReqVO pageReqVO = new ProjectBasePageReqVO();
        ProjectBaseDO project = randomPojo(ProjectBaseDO.class);
        PageResult<ProjectBaseDO> pageResult = new PageResult<>(Collections.singletonList(project), 1L);
        when(projectBaseMapper.selectPage(eq(pageReqVO))).thenReturn(pageResult);

        PageResult<ProjectBaseDO> result = projectBaseService.getProjectPage(pageReqVO);

        assertPojoEquals(pageResult, result);
    }

    private void assertInvalidProductQty(BigDecimal productQty) {
        ProjectBaseSaveReqVO createReqVO = randomPojo(ProjectBaseSaveReqVO.class, o -> {
            o.setId(null);
            o.setProjectCode("PJ-INVALID-QTY-" + String.valueOf(productQty));
            setPropertyIfPresent(o, "projectType", "REPAIR");
        });
        setRequiredProperty(createReqVO, "productQty", productQty);
        assertServiceException(() -> projectBaseService.createProject(createReqVO),
                revisedErrorCode("PROJECT_PRODUCT_QUANTITY_INVALID"));
    }

    private ProjectBaseStatusTransitionReqVO transitionRequest(String reason) {
        ProjectBaseStatusTransitionReqVO reqVO = new ProjectBaseStatusTransitionReqVO();
        reqVO.setId(100L);
        reqVO.setTargetStatus(ProjectMainStatusEnum.OPENED.getStatus());
        reqVO.setActionType("open");
        reqVO.setActionName("开单");
        reqVO.setReason(reason);
        reqVO.setRemark("状态动作入口");
        return reqVO;
    }

    private static String supplementaryPlaneText(int codePointCount) {
        return String.join("", Collections.nCopies(codePointCount, "\uD83D\uDEE0"));
    }

    private ProjectLifecycleServiceImpl newRealLifecycleService() {
        ProjectLifecycleServiceImpl lifecycleService = new ProjectLifecycleServiceImpl();
        ReflectionTestUtils.setField(lifecycleService, "projectBaseMapper", projectBaseMapper);
        ReflectionTestUtils.setField(lifecycleService, "projectLifecycleTransitionPolicy",
                new ProjectLifecycleTransitionPolicy());
        ReflectionTestUtils.setField(lifecycleService, "projectOperationLogService", projectOperationLogService);
        return lifecycleService;
    }

    private static Map<String, Object> projectSnapshot(ProjectBaseDO project) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", project.getId());
        snapshot.put("projectCode", project.getProjectCode());
        snapshot.put("projectName", project.getProjectName());
        snapshot.put("customerName", project.getCustomerName());
        snapshot.put("contactNo", project.getContactNo());
        snapshot.put("orderDate", project.getOrderDate());
        snapshot.put("productName", project.getProductName());
        snapshot.put("specModel", project.getSpecModel());
        snapshot.put("productQty", project.getProductQty());
        snapshot.put("productUnit", project.getProductUnit());
        snapshot.put("parentProjectId", project.getParentProjectId());
        snapshot.put("sourceProjectId", project.getSourceProjectId());
        snapshot.put("contractId", project.getContractId());
        snapshot.put("ownerUserId", project.getOwnerUserId());
        snapshot.put("ownerDeptId", project.getOwnerDeptId());
        snapshot.put("status", project.getStatus());
        snapshot.put("acceptanceStatus", project.getAcceptanceStatus());
        snapshot.put("contractAmount", project.getContractAmount());
        snapshot.put("receivedAmount", project.getReceivedAmount());
        snapshot.put("totalCostAmount", project.getTotalCostAmount());
        snapshot.put("profitAmount", project.getProfitAmount());
        snapshot.put("profitRate", project.getProfitRate());
        snapshot.put("progressPercent", project.getProgressPercent());
        snapshot.put("startDate", project.getStartDate());
        snapshot.put("planFinishDate", project.getPlanFinishDate());
        snapshot.put("finishDate", project.getFinishDate());
        snapshot.put("warrantyStartDate", project.getWarrantyStartDate());
        snapshot.put("warrantyEndDate", project.getWarrantyEndDate());
        snapshot.put("customData", project.getCustomData());
        snapshot.put("remark", project.getRemark());
        return snapshot;
    }

    private static void assertSnapshotContains(Map<String, Object> expected, Map<String, Object> actual) {
        assertTrue(actual.keySet().containsAll(expected.keySet()));
        expected.forEach((key, value) -> assertEquals(value, actual.get(key), key));
    }

    private void assertManualFactDrivenTransitionRejected(String targetStatus) {
        ProjectBaseStatusTransitionReqVO reqVO = new ProjectBaseStatusTransitionReqVO();
        reqVO.setId(100L);
        reqVO.setTargetStatus(targetStatus);
        reqVO.setActionType("manual-transition");
        reqVO.setActionName("人工流转");

        assertServiceException(() -> projectBaseService.transitionProject(10L, 20L, reqVO),
                PROJECT_STATUS_TRANSITION_INVALID);

        verify(projectLifecycleService, never()).transition(any(ProjectLifecycleTransitionReqDTO.class));
    }

    private void assertInvalidUpdateProductQty(BigDecimal productQty) {
        ProjectBaseDO dbProject = projectWithQuantity("10.0000");
        ProjectBaseSaveReqVO updateReqVO = updateRequest(dbProject, "10.0000");
        setRequiredProperty(updateReqVO, "productQty", productQty);

        assertServiceException(() -> projectBaseService.updateProject(updateReqVO),
                revisedErrorCode("PROJECT_PRODUCT_QUANTITY_INVALID"));

        assertTrue(mockingDetails(projectBaseMapper).getInvocations().stream()
                .noneMatch(invocation -> invocation.getMethod().getName().equals("selectByIdForUpdate")));
    }

    private void assertQuantityChangeForbidden(String requestedQty,
                                               boolean acceptanceExists, boolean inboundExists) {
        ProjectBaseDO dbProject = projectWithQuantity("10.0000");
        ProjectBaseSaveReqVO updateReqVO = updateRequest(dbProject, requestedQty);
        stubRequiredMethod(projectBaseMapper, "selectByIdForUpdate", dbProject, dbProject.getId());
        stubRequiredMethod(projectAcceptanceRecordMapper, "existsByProjectId", acceptanceExists, dbProject.getId());
        stubRequiredMethod(projectProductInboundMapper, "existsByProjectId", inboundExists, dbProject.getId());

        assertServiceException(() -> projectBaseService.updateProject(updateReqVO),
                revisedErrorCode("PROJECT_PRODUCT_QUANTITY_CHANGE_FORBIDDEN"));

        assertInvocationBefore(projectBaseMapper, "selectByIdForUpdate",
                projectAcceptanceRecordMapper, "existsByProjectId");
        assertInvocationBefore(projectAcceptanceRecordMapper, "existsByProjectId",
                projectProductInboundMapper, "existsByProjectId");
        verify(projectBaseMapper, never()).updateById(any(ProjectBaseDO.class));
    }

    private ProjectBaseDO projectWithQuantity(String productQty) {
        return ProjectBaseDO.builder()
                .id(10L)
                .projectCode("PJ-LOCK-001")
                .projectName("锁顺序测试项目")
                .status("draft")
                .productQty(new BigDecimal(productQty))
                .build();
    }

    private ProjectBaseSaveReqVO updateRequest(ProjectBaseDO project, String productQty) {
        ProjectBaseSaveReqVO reqVO = randomPojo(ProjectBaseSaveReqVO.class, o -> {
            o.setId(project.getId());
            o.setProjectCode(project.getProjectCode());
            setPropertyIfPresent(o, "projectType", null);
        });
        setRequiredProperty(reqVO, "productQty", new BigDecimal(productQty));
        return reqVO;
    }

    private void stubExistingProjectLookup(ProjectBaseDO project) {
        stubRequiredMethod(projectBaseMapper, "selectByIdForUpdate", project, project.getId());
    }

    private void stubRequiredMethod(Object mock, String methodName, Object result, Object argument) {
        Method method = findMethod(mock, methodName);
        assertNotNull(method, "Missing mapper method: " + methodName);
        stubMethod(mock, method, result, argument);
    }

    private void stubMethod(Object mock, Method method, Object result, Object argument) {
        Object stubTarget = doReturn(result).when(mock);
        assertDoesNotThrow(() -> method.invoke(stubTarget, argument),
                "Cannot stub mapper method: " + method.getName());
    }

    private Method findMethod(Object mock, String methodName) {
        for (Method method : mock.getClass().getMethods()) {
            if (method.getName().equals(methodName) && method.getParameterCount() == 1) {
                return method;
            }
        }
        return null;
    }

    private void assertInvocationBefore(Object firstMock, String firstMethod,
                                        Object secondMock, String secondMethod) {
        int firstSequence = invocationSequence(firstMock, firstMethod);
        int secondSequence = invocationSequence(secondMock, secondMethod);
        assertTrue(firstSequence < secondSequence,
                firstMethod + " must run before " + secondMethod);
    }

    private int invocationSequence(Object mock, String methodName) {
        return mockingDetails(mock).getInvocations().stream()
                .filter(invocation -> invocation.getMethod().getName().equals(methodName))
                .mapToInt(Invocation::getSequenceNumber)
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing mapper invocation: " + methodName));
    }

    private ErrorCode revisedErrorCode(String fieldName) {
        return assertDoesNotThrow(
                () -> (ErrorCode) ErrorCodeConstants.class.getField(fieldName).get(null),
                "Missing error code: " + fieldName);
    }

    private void setPropertyIfPresent(Object bean, String propertyName, Object value) {
        BeanWrapper wrapper = new BeanWrapperImpl(bean);
        if (wrapper.isWritableProperty(propertyName)) {
            wrapper.setPropertyValue(propertyName, value);
        }
    }

    private void setRequiredProperty(Object bean, String propertyName, Object value) {
        BeanWrapper wrapper = new BeanWrapperImpl(bean);
        assertTrue(wrapper.isWritableProperty(propertyName),
                "Missing writable property: " + bean.getClass().getSimpleName() + "." + propertyName);
        wrapper.setPropertyValue(propertyName, value);
    }

}
