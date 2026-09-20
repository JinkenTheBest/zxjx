package cn.iocoder.yudao.module.project.controller.admin.quality;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptancePageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptanceRespVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptanceSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceRecordDO;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceResultEnum;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceStatusEnum;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceTypeEnum;
import cn.iocoder.yudao.module.project.service.quality.ProjectAcceptanceService;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceRecordMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectReworkRecordMapper;
import cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler;
import cn.iocoder.yudao.module.project.service.quality.ProjectQualityResponseAssembler;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectAcceptanceControllerTest extends BaseMockitoUnitTest {

    @Test
    void testSaveVoUsesSystemDerivedBatchContract() throws Exception {
        assertField(ProjectAcceptanceSaveReqVO.class, "batchQty", BigDecimal.class);
        assertField(ProjectAcceptanceSaveReqVO.class, "acceptanceType", String.class);
        assertField(ProjectAcceptanceSaveReqVO.class, "sourceAcceptanceId", Long.class);
        assertField(ProjectAcceptanceSaveReqVO.class, "reworkId", Long.class);
        assertField(ProjectAcceptanceSaveReqVO.class, "qualifiedQty", BigDecimal.class);
        assertField(ProjectAcceptanceSaveReqVO.class, "unqualifiedQty", BigDecimal.class);
        assertNull(findField(ProjectAcceptanceSaveReqVO.class, "result"));
        assertNull(findField(ProjectAcceptanceSaveReqVO.class, "processTaskId"));
    }

    @Test
    void testResponseExposesBatchAndSourceFacts() throws Exception {
        assertField(ProjectAcceptanceRespVO.class, "batchQty", BigDecimal.class);
        assertField(ProjectAcceptanceRespVO.class, "acceptanceType", String.class);
        assertField(ProjectAcceptanceRespVO.class, "sourceAcceptanceId", Long.class);
        assertField(ProjectAcceptanceRespVO.class, "reworkId", Long.class);
    }

    @InjectMocks
    private ProjectAcceptanceController projectAcceptanceController;

    @Mock
    private ProjectAcceptanceService projectAcceptanceService;

    @Mock
    private ProjectBaseMapper projectBaseMapper;
    @Mock
    private ProjectProcessTaskMapper processTaskMapper;
    @Mock
    private ProjectAcceptanceRecordMapper acceptanceRecordMapper;
    @Mock
    private ProjectReworkRecordMapper reworkRecordMapper;
    @Mock
    private AdminUserApi adminUserApi;

    @BeforeEach
    void setUpAssemblers() {
        ProjectResponseNameAssembler projectNameAssembler = new ProjectResponseNameAssembler();
        ReflectionTestUtils.setField(projectNameAssembler, "projectBaseMapper", projectBaseMapper);
        ProjectQualityResponseAssembler qualityResponseAssembler = new ProjectQualityResponseAssembler();
        ReflectionTestUtils.setField(qualityResponseAssembler, "processTaskMapper", processTaskMapper);
        ReflectionTestUtils.setField(qualityResponseAssembler, "acceptanceRecordMapper", acceptanceRecordMapper);
        ReflectionTestUtils.setField(qualityResponseAssembler, "reworkRecordMapper", reworkRecordMapper);
        ReflectionTestUtils.setField(qualityResponseAssembler, "adminUserApi", adminUserApi);
        ReflectionTestUtils.setField(projectAcceptanceController, "projectNameAssembler", projectNameAssembler);
        ReflectionTestUtils.setField(projectAcceptanceController, "qualityResponseAssembler", qualityResponseAssembler);
    }

    @Test
    void testControllerDoesNotExposeDirectAcceptanceCreation() {
        assertNull(findMethod(ProjectAcceptanceController.class, "createAcceptance"));
    }

    @Test
    void testGetAcceptance() {
        stubNames();
        when(projectAcceptanceService.validateAcceptanceRecord(eq(100L))).thenReturn(acceptanceDO());

        CommonResult<ProjectAcceptanceRespVO> result = projectAcceptanceController.getAcceptanceRecord(100L);

        assertTrue(result.isSuccess());
        assertEquals(100L, result.getData().getId());
        assertEquals("YS-001", result.getData().getAcceptanceNo());
        assertEquals(10L, result.getData().getProjectId());
        assertEquals("检修项目", result.getData().getProjectName());
        assertEquals(30L, result.getData().getInspectorUserId());
        assertEquals("检验员", result.getData().getInspectorUserName());
        verify(projectAcceptanceService).validateAcceptanceRecord(eq(100L));
    }

    @Test
    void testGetAcceptancePage() {
        stubNames();
        ProjectAcceptancePageReqVO pageReqVO = new ProjectAcceptancePageReqVO();
        PageResult<ProjectAcceptanceRecordDO> pageResult =
                new PageResult<>(Collections.singletonList(acceptanceDO()), 1L);
        when(projectAcceptanceService.getAcceptanceRecordPage(eq(pageReqVO))).thenReturn(pageResult);

        CommonResult<PageResult<ProjectAcceptanceRespVO>> result =
                projectAcceptanceController.getAcceptanceRecordPage(pageReqVO);

        assertTrue(result.isSuccess());
        assertEquals(1L, result.getData().getTotal());
        assertEquals("YS-001", result.getData().getList().get(0).getAcceptanceNo());
        assertEquals("检修项目", result.getData().getList().get(0).getProjectName());
        assertEquals("检验员", result.getData().getList().get(0).getInspectorUserName());
        verify(projectAcceptanceService).getAcceptanceRecordPage(eq(pageReqVO));
    }

    private ProjectAcceptanceSaveReqVO saveReqVO() {
        ProjectAcceptanceSaveReqVO reqVO = new ProjectAcceptanceSaveReqVO();
        reqVO.setAcceptanceNo("YS-001");
        reqVO.setProjectId(10L);
        reqVO.setBatchQty(BigDecimal.ONE);
        reqVO.setAcceptanceType(ProjectAcceptanceTypeEnum.INITIAL.getType());
        reqVO.setQualifiedQty(BigDecimal.ONE);
        reqVO.setUnqualifiedQty(BigDecimal.ZERO);
        reqVO.setAcceptanceDate(LocalDate.of(2026, 7, 9));
        return reqVO;
    }

    private ProjectAcceptanceRecordDO acceptanceDO() {
        return ProjectAcceptanceRecordDO.builder()
                .id(100L)
                .acceptanceNo("YS-001")
                .projectId(10L)
                .inspectorUserId(30L)
                .status(ProjectAcceptanceStatusEnum.QUALIFIED.getStatus())
                .result(ProjectAcceptanceResultEnum.QUALIFIED.getResult())
                .build();
    }

    private void stubNames() {
        when(projectBaseMapper.selectNamesByAuthorizedIds(Collections.singletonList(10L)))
                .thenReturn(Collections.singletonList(ProjectBaseDO.builder().id(10L).projectName("检修项目").build()));
        AdminUserRespDTO user = new AdminUserRespDTO();
        user.setId(30L);
        user.setNickname("检验员");
        when(adminUserApi.getUserList(Collections.singletonList(30L))).thenReturn(Collections.singletonList(user));
    }

    private void assertField(Class<?> type, String fieldName, Class<?> fieldType) throws Exception {
        Field field = findField(type, fieldName);
        assertNotNull(field, fieldName);
        assertEquals(fieldType, field.getType());
    }

    private Field findField(Class<?> type, String fieldName) {
        Class<?> current = type;
        while (current != null) {
            try {
                return current.getDeclaredField(fieldName);
            } catch (NoSuchFieldException ignored) {
                current = current.getSuperclass();
            }
        }
        return null;
    }

    private java.lang.reflect.Method findMethod(Class<?> type, String methodName) {
        for (java.lang.reflect.Method method : type.getDeclaredMethods()) {
            if (method.getName().equals(methodName)) {
                return method;
            }
        }
        return null;
    }

}
