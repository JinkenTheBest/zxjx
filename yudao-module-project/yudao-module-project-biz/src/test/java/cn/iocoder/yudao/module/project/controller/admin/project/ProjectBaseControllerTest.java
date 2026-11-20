package cn.iocoder.yudao.module.project.controller.admin.project;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.ai.vo.ProjectAiResultRespVO;
import cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectBasePageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectBaseRespVO;
import cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectBaseSaveReqVO;
import cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectBaseStatusTransitionReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import cn.iocoder.yudao.module.project.service.ai.ProjectAiAnalysisService;
import cn.iocoder.yudao.module.project.service.project.ProjectBaseService;
import cn.iocoder.yudao.module.project.service.project.ProjectBaseResponseAssembler;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.springframework.beans.BeanWrapper;
import org.springframework.beans.BeanWrapperImpl;

import javax.validation.ConstraintViolation;
import javax.validation.Validation;
import javax.validation.Validator;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectBaseControllerTest extends BaseMockitoUnitTest {

    private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();

    @InjectMocks
    private ProjectBaseController projectBaseController;

    @Mock
    private ProjectBaseService projectBaseService;
    @Mock
    private ProjectAiAnalysisService projectAiAnalysisService;
    @Mock
    private ProjectBaseResponseAssembler projectBaseResponseAssembler;

    @Test
    void testCreateProject() {
        ProjectBaseSaveReqVO createReqVO = saveReqVO();
        when(projectBaseService.createProject(eq(createReqVO))).thenReturn(100L);

        CommonResult<Long> result = projectBaseController.createProject(createReqVO);

        assertTrue(result.isSuccess());
        assertEquals(100L, result.getData());
    }

    @Test
    void testUpdateProject() {
        ProjectBaseSaveReqVO updateReqVO = saveReqVO();
        updateReqVO.setId(100L);

        CommonResult<Boolean> result = projectBaseController.updateProject(updateReqVO);

        assertTrue(result.isSuccess());
        assertEquals(Boolean.TRUE, result.getData());
        verify(projectBaseService).updateProject(eq(updateReqVO));
    }

    @Test
    void testDeleteProject() {
        Long loginUserId = 30L;

        CommonResult<Boolean> result;
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(loginUserId);
            result = projectBaseController.deleteProject(100L);
        }

        assertTrue(result.isSuccess());
        assertEquals(Boolean.TRUE, result.getData());
        verify(projectBaseService).deleteProject(eq(100L), eq(loginUserId));
    }

    @Test
    void testTransitionProject_usesLifecycleOperator() {
        Long loginUserId = 30L;
        Long loginDeptId = 40L;
        ProjectBaseStatusTransitionReqVO reqVO = transitionReqVO();

        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(loginUserId);
            security.when(SecurityFrameworkUtils::getLoginUserDeptId).thenReturn(loginDeptId);

            CommonResult<Boolean> result = projectBaseController.transitionProject(reqVO);

            assertTrue(result.isSuccess());
            assertEquals(Boolean.TRUE, result.getData());
            verify(projectBaseService).transitionProject(eq(loginUserId), eq(loginDeptId), eq(reqVO));
        }
    }

    @Test
    void testGetProject_includesLatestAiResult() {
        ProjectBaseDO project = projectDO(100L);
        ProjectAiResultRespVO aiResult = new ProjectAiResultRespVO()
                .setId(900L)
                .setBizType(ProjectBizTypeConstants.PROJECT)
                .setBizId(100L)
                .setRiskLevel("high")
                .setSummary("系统识别到项目成本占比偏高。");
        when(projectBaseService.validateProject(eq(100L))).thenReturn(project);
        when(projectAiAnalysisService.getLatestResult(eq(ProjectBizTypeConstants.PROJECT), eq(100L)))
                .thenReturn(aiResult);

        CommonResult<ProjectBaseRespVO> result = projectBaseController.getProject(100L);

        assertTrue(result.isSuccess());
        assertEquals(100L, result.getData().getId());
        assertEquals("PJ-001", result.getData().getProjectCode());
        assertEquals("Pump Station Repair", result.getData().getProjectName());
        assertEquals("REPAIR", getRequiredProperty(result.getData(), "projectType"));
        assertEquals("液压支架", getRequiredProperty(result.getData(), "productName"));
        assertEquals("ZY6800", getRequiredProperty(result.getData(), "specModel"));
        assertEquals(0, new BigDecimal("10.0000")
                .compareTo((BigDecimal) getRequiredProperty(result.getData(), "productQty")));
        assertEquals("台", getRequiredProperty(result.getData(), "productUnit"));
        assertEquals(500L, result.getData().getContractId());
        assertEquals(900L, result.getData().getAiResult().getId());
        assertEquals("high", result.getData().getAiResult().getRiskLevel());
        verify(projectBaseService).validateProject(eq(100L));
        verify(projectAiAnalysisService).getLatestResult(eq(ProjectBizTypeConstants.PROJECT), eq(100L));
        verify(projectBaseResponseAssembler).fill(argThat(rows -> rows.size() == 1
                && rows.get(0) == result.getData()));
    }

    @Test
    void testGetProjectPage() {
        ProjectBasePageReqVO pageReqVO = new ProjectBasePageReqVO();
        PageResult<ProjectBaseDO> pageResult = new PageResult<>(
                Collections.singletonList(projectDO(100L)), 1L);
        when(projectBaseService.getProjectPage(eq(pageReqVO))).thenReturn(pageResult);

        CommonResult<PageResult<ProjectBaseRespVO>> result = projectBaseController.getProjectPage(pageReqVO);

        assertTrue(result.isSuccess());
        assertEquals(1L, result.getData().getTotal());
        assertEquals(100L, result.getData().getList().get(0).getId());
        assertEquals("REPAIR", getRequiredProperty(result.getData().getList().get(0), "projectType"));
        assertEquals("PJ-001", result.getData().getList().get(0).getProjectCode());
        assertEquals(0, new BigDecimal("10.0000").compareTo((BigDecimal) getRequiredProperty(
                result.getData().getList().get(0), "productQty")));
        assertEquals(500L, result.getData().getList().get(0).getContractId());
        verify(projectBaseService).getProjectPage(eq(pageReqVO));
        verify(projectBaseResponseAssembler).fill(result.getData().getList());
    }

    @Test
    void testPageRequestExposesContractFilterButSaveStillCannotAssignContract() {
        ProjectBasePageReqVO pageReqVO = new ProjectBasePageReqVO();
        pageReqVO.setContractId(500L);

        assertEquals(500L, pageReqVO.getContractId());
        assertFalse(Arrays.stream(ProjectBaseSaveReqVO.class.getDeclaredFields())
                .anyMatch(field -> field.getName().equals("contractId")));
    }

    @Test
    void testSaveReqVO_productQtyRequiredAndPositive() {
        assertProductQtyViolation(null, true, ProjectBaseSaveReqVO.Create.class);
        assertProductQtyViolation(null, false);
        assertProductQtyViolation(BigDecimal.ZERO, true, ProjectBaseSaveReqVO.Create.class);
        assertProductQtyViolation(BigDecimal.ZERO, true);
        assertProductQtyViolation(new BigDecimal("-0.0001"), true);
        assertProductQtyViolation(new BigDecimal("0.0001"), false);
        assertProductQtyViolation(new BigDecimal("99999999999999"), false);
        assertProductQtyViolation(new BigDecimal("99999999999999.0001"), true);
        assertProductQtyViolation(new BigDecimal("9007199254740991"), true);
        assertProductQtyViolation(new BigDecimal("1.00001"), true);
    }

    @Test
    void testSaveReqVO_contractAmountCanBeOmittedOrNonNegativeWithAtMostTwoDecimals() {
        assertContractAmountViolation(null, false);
        assertContractAmountViolation(BigDecimal.ZERO, false);
        assertContractAmountViolation(new BigDecimal("0.00"), false);
        assertContractAmountViolation(new BigDecimal("-0.01"), true);
        assertContractAmountViolation(new BigDecimal("0.01"), false);
        assertContractAmountViolation(new BigDecimal("100.00"), false);
        assertContractAmountViolation(new BigDecimal("1.001"), true);
        assertContractAmountViolation(new BigDecimal("10000000000000000.00"), true);
    }

    @Test
    void testSaveReqVO_doesNotExposeContractId() {
        assertFalse(Arrays.stream(ProjectBaseSaveReqVO.class.getDeclaredFields())
                .anyMatch(field -> field.getName().equals("contractId")));
    }

    private ProjectBaseSaveReqVO saveReqVO() {
        ProjectBaseSaveReqVO reqVO = new ProjectBaseSaveReqVO();
        reqVO.setProjectCode("PJ-001");
        reqVO.setProjectName("Pump Station Repair");
        reqVO.setCustomerId(600L);
        reqVO.setOwnerUserId(10L);
        reqVO.setOwnerDeptId(20L);
        reqVO.setStatus("draft");
        setPropertyIfPresent(reqVO, "projectType", "REPAIR");
        setPropertyIfPresent(reqVO, "productName", "液压支架");
        setPropertyIfPresent(reqVO, "specModel", "ZY6800");
        setPropertyIfPresent(reqVO, "productQty", new BigDecimal("10.0000"));
        setPropertyIfPresent(reqVO, "productUnit", "台");
        reqVO.setContractAmount(new BigDecimal("100000.00"));
        reqVO.setStartDate(LocalDate.of(2026, 7, 1));
        reqVO.setPlanFinishDate(LocalDate.of(2026, 7, 31));
        return reqVO;
    }

    private ProjectBaseStatusTransitionReqVO transitionReqVO() {
        ProjectBaseStatusTransitionReqVO reqVO = new ProjectBaseStatusTransitionReqVO();
        reqVO.setId(100L);
        reqVO.setTargetStatus("opened");
        reqVO.setActionType("open");
        reqVO.setActionName("开单");
        reqVO.setReason("客户确认开单");
        reqVO.setRemark("状态动作入口");
        return reqVO;
    }

    private ProjectBaseDO projectDO(Long id) {
        return ProjectBaseDO.builder()
                .id(id)
                .projectCode("PJ-001")
                .projectName("Pump Station Repair")
                .projectType("REPAIR")
                .customerName("Mine Group")
                .ownerUserId(10L)
                .ownerDeptId(20L)
                .contractId(500L)
                .status("draft")
                .productName("液压支架")
                .specModel("ZY6800")
                .productQty(new BigDecimal("10.0000"))
                .productUnit("台")
                .contractAmount(new BigDecimal("100000.00"))
                .startDate(LocalDate.of(2026, 7, 1))
                .planFinishDate(LocalDate.of(2026, 7, 31))
                .build();
    }

    private void assertProductQtyViolation(BigDecimal value, boolean expectedViolation, Class<?>... groups) {
        ProjectBaseSaveReqVO reqVO = saveReqVO();
        setRequiredProperty(reqVO, "productQty", value);
        Set<ConstraintViolation<ProjectBaseSaveReqVO>> violations = VALIDATOR.validate(reqVO, groups);
        boolean actualViolation = violations.stream()
                .anyMatch(violation -> violation.getPropertyPath().toString().equals("productQty"));
        assertEquals(expectedViolation, actualViolation,
                "Unexpected productQty validation result for " + value);
    }

    private void assertContractAmountViolation(BigDecimal value, boolean expectedViolation) {
        ProjectBaseSaveReqVO reqVO = saveReqVO();
        reqVO.setContractAmount(value);
        Set<ConstraintViolation<ProjectBaseSaveReqVO>> violations = VALIDATOR.validate(reqVO);
        boolean actualViolation = violations.stream()
                .anyMatch(violation -> violation.getPropertyPath().toString().equals("contractAmount"));
        assertEquals(expectedViolation, actualViolation,
                "Unexpected contractAmount validation result for " + value);
    }

    private Object getRequiredProperty(Object bean, String propertyName) {
        BeanWrapper wrapper = new BeanWrapperImpl(bean);
        assertTrue(wrapper.isReadableProperty(propertyName),
                "Missing readable property: " + bean.getClass().getSimpleName() + "." + propertyName);
        return wrapper.getPropertyValue(propertyName);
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
