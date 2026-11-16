package cn.iocoder.yudao.module.project.service.quality;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.mobile.ProjectMobileAcceptanceController;
import cn.iocoder.yudao.module.project.controller.admin.mobile.ProjectMobileReworkController;
import cn.iocoder.yudao.module.project.controller.admin.quality.ProjectAcceptanceApplicationController;
import cn.iocoder.yudao.module.project.controller.admin.quality.ProjectAcceptanceController;
import cn.iocoder.yudao.module.project.controller.admin.quality.ProjectReworkController;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptanceApplicationPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptanceApplicationRespVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptancePageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptanceRespVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectReworkPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectReworkRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceApplicationDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceRecordDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectReworkRecordDO;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceApplicationMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceRecordMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectReworkRecordMapper;
import cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProjectQualityResponseAssemblerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectQualityResponseAssembler assembler;
    @Mock
    private ProjectProcessTaskMapper processTaskMapper;
    @Mock
    private ProjectAcceptanceRecordMapper acceptanceRecordMapper;
    @Mock
    private ProjectAcceptanceApplicationMapper acceptanceApplicationMapper;
    @Mock
    private SecurityFrameworkService securityFrameworkService;
    @Mock
    private ProjectReworkRecordMapper reworkRecordMapper;
    @Mock
    private AdminUserApi adminUserApi;
    @Mock
    private ProjectAcceptanceProgressQueryService acceptanceProgressQueryService;

    @Test
    void fillApplicationPageBatchesNamesAndPreservesReviewFacts() {
        ProjectAcceptanceApplicationRespVO first = application();
        ProjectAcceptanceApplicationRespVO second = application();
        second.setId(101L);
        PageResult<ProjectAcceptanceApplicationRespVO> page =
                new PageResult<>(Arrays.asList(first, second), 17L);
        when(processTaskMapper.selectBatchIds(Collections.singletonList(10L))).thenReturn(
                Collections.singletonList(ProjectProcessTaskDO.builder().id(10L).processName("精加工").build()));
        when(acceptanceRecordMapper.selectBatchIds(Arrays.asList(20L, 21L))).thenReturn(Arrays.asList(
                acceptance(20L, "YS-SOURCE"), acceptance(21L, "YS-RESULT")));
        when(reworkRecordMapper.selectBatchIds(Collections.singletonList(30L))).thenReturn(
                Collections.singletonList(ProjectReworkRecordDO.builder().id(30L).reworkNo("FX-003").build()));
        when(adminUserApi.getUserList(Arrays.asList(40L, 41L))).thenReturn(
                Arrays.asList(user(40L, "申请人甲"), user(41L, "验收人乙")));

        assertSame(page, assembler.fillApplication(page));
        verify(acceptanceProgressQueryService).fill(Arrays.asList(first, second));

        assertEquals(17L, page.getTotal());
        assertEquals(Arrays.asList(first, second), page.getList());
        for (ProjectAcceptanceApplicationRespVO response : page.getList()) {
            assertEquals("精加工", response.getProcessName());
            assertEquals("YS-SOURCE", response.getSourceAcceptanceNo());
            assertEquals("YS-RESULT", response.getAcceptanceRecordNo());
            assertEquals("FX-003", response.getReworkNo());
            assertEquals("申请人甲", response.getApplicantUserName());
            assertEquals("验收人乙", response.getInspectorUserName());
            assertEquals(10L, response.getProcessTaskId());
            assertEquals(20L, response.getSourceAcceptanceId());
            assertEquals(21L, response.getAcceptanceRecordId());
            assertEquals(30L, response.getReworkId());
            assertEquals(40L, response.getApplicantUserId());
            assertEquals(41L, response.getInspectorUserId());
            assertEquals(LocalDateTime.of(2026, 8, 30, 9, 0), response.getApplyTime());
            assertEquals(LocalDateTime.of(2026, 8, 31, 10, 0), response.getInspectTime());
            assertEquals("rework_pending", response.getStatus());
            assertEquals("mixed", response.getResult());
            assertEquals(new BigDecimal("10.0000"), response.getBatchQty());
            assertEquals(new BigDecimal("8.0000"), response.getQualifiedQty());
            assertEquals(new BigDecimal("2.0000"), response.getUnqualifiedQty());
        }
        verify(processTaskMapper).selectBatchIds(Collections.singletonList(10L));
        verify(acceptanceRecordMapper).selectBatchIds(Arrays.asList(20L, 21L));
        verify(reworkRecordMapper).selectBatchIds(Collections.singletonList(30L));
        verify(adminUserApi).getUserList(Arrays.asList(40L, 41L));
        verifyNoMoreInteractions(processTaskMapper, acceptanceRecordMapper, reworkRecordMapper, adminUserApi);
    }

    @Test
    void fillAcceptanceDetailUsesRealNumbersAndNames() {
        ProjectAcceptanceRespVO response = new ProjectAcceptanceRespVO();
        response.setId(100L);
        response.setAcceptanceNo("YS-100");
        response.setProcessTaskId(10L);
        response.setSourceAcceptanceId(20L);
        response.setReworkId(30L);
        response.setInspectorUserId(41L);
        response.setQualifiedQty(new BigDecimal("3.5000"));
        when(processTaskMapper.selectBatchIds(Collections.singletonList(10L))).thenReturn(
                Collections.singletonList(ProjectProcessTaskDO.builder().id(10L).processName("检验").build()));
        when(acceptanceRecordMapper.selectBatchIds(Collections.singletonList(20L))).thenReturn(
                Collections.singletonList(acceptance(20L, "YS-20")));
        when(reworkRecordMapper.selectBatchIds(Collections.singletonList(30L))).thenReturn(
                Collections.singletonList(ProjectReworkRecordDO.builder().id(30L).reworkNo("FX-30").build()));
        when(adminUserApi.getUserList(Collections.singletonList(41L))).thenReturn(
                Collections.singletonList(user(41L, "检验员")));

        assertSame(response, assembler.fillAcceptance(response));

        assertEquals("检验", response.getProcessName());
        assertEquals("YS-20", response.getSourceAcceptanceNo());
        assertEquals("FX-30", response.getReworkNo());
        assertEquals("检验员", response.getInspectorUserName());
        assertEquals("YS-100", response.getAcceptanceNo());
        assertEquals(100L, response.getId());
        assertEquals(new BigDecimal("3.5000"), response.getQualifiedQty());
    }

    @Test
    void fillReworkPagePreservesOrderAndSeparatesSourceFromVerification() {
        ProjectReworkRespVO first = new ProjectReworkRespVO();
        first.setId(1L);
        first.setAcceptanceId(20L);
        first.setVerifyAcceptanceId(21L);
        first.setStatus("pending_rectification");
        ProjectReworkRespVO second = new ProjectReworkRespVO();
        second.setId(2L);
        second.setAcceptanceId(21L);
        PageResult<ProjectReworkRespVO> page = new PageResult<>(Arrays.asList(first, second), 11L);
        when(acceptanceRecordMapper.selectBatchIds(Arrays.asList(20L, 21L))).thenReturn(Arrays.asList(
                acceptance(20L, "YS-20"), acceptance(21L, "YS-21")));

        assertSame(page, assembler.fillRework(page));

        assertEquals(11L, page.getTotal());
        assertSame(first, page.getList().get(0));
        assertSame(second, page.getList().get(1));
        assertEquals("YS-20", first.getAcceptanceNo());
        assertEquals("YS-21", first.getVerifyAcceptanceNo());
        assertEquals("YS-21", second.getAcceptanceNo());
        assertNull(second.getVerifyAcceptanceNo());
        assertEquals("pending_rectification", first.getStatus());
        assertEquals(20L, first.getAcceptanceId());
        assertEquals(21L, first.getVerifyAcceptanceId());
        verify(acceptanceRecordMapper).selectBatchIds(Arrays.asList(20L, 21L));
        verifyNoInteractions(processTaskMapper, reworkRecordMapper, adminUserApi);
    }

    @Test
    void pendingReinspectionIsExposedBeforeAnAcceptanceRecordExists() {
        ProjectReworkRespVO response = new ProjectReworkRespVO();
        response.setId(1L);
        response.setProjectId(10L);
        response.setAcceptanceId(20L);
        response.setStatus("pending_recheck");
        when(acceptanceApplicationMapper.selectPendingReinspections(Collections.singleton(1L)))
                .thenReturn(Arrays.asList(
                        ProjectAcceptanceApplicationDO.builder().id(103L).reworkId(1L).projectId(11L)
                                .sourceAcceptanceId(20L).acceptanceNo("WRONG-PROJECT").status("submitted").build(),
                        ProjectAcceptanceApplicationDO.builder().id(102L).reworkId(1L).projectId(10L)
                                .sourceAcceptanceId(20L).acceptanceNo("YA-PENDING").status("submitted").build()));
        when(securityFrameworkService.hasPermission("project:acceptance-application:query")).thenReturn(true, false);

        assertSame(response, assembler.fillRework(response));
        assertTrue(response.isPendingReinspection());
        assertEquals(102L, response.getPendingReinspectionApplicationId());
        assertEquals("YA-PENDING", response.getPendingReinspectionApplicationNo());
        assertEquals("submitted", response.getPendingReinspectionApplicationStatus());
        assertNull(response.getVerifyAcceptanceId());
        assertEquals("pending_recheck", response.getStatus());

        assertSame(response, assembler.fillRework(response));
        assertTrue(response.isPendingReinspection());
        assertNull(response.getPendingReinspectionApplicationId());
        assertNull(response.getPendingReinspectionApplicationNo());
        assertNull(response.getPendingReinspectionApplicationStatus());
    }

    @Test
    void missingOrFilteredRelationsRemainNullWithoutIdFallback() {
        ProjectAcceptanceApplicationRespVO response = application();
        assertSame(response, assembler.fillApplication(response));
        assertNull(response.getProcessName());
        assertNull(response.getSourceAcceptanceNo());
        assertNull(response.getAcceptanceRecordNo());
        assertNull(response.getReworkNo());
        assertNull(response.getApplicantUserName());
        assertNull(response.getInspectorUserName());
        assertEquals(20L, response.getSourceAcceptanceId());
        assertEquals(41L, response.getInspectorUserId());
    }

    @Test
    void optionalNullRelationsDoNotTriggerQueries() {
        assertNotNull(assembler.fillApplication(new ProjectAcceptanceApplicationRespVO()));
        assertNotNull(assembler.fillAcceptance(new ProjectAcceptanceRespVO()));
        assertNotNull(assembler.fillRework(new ProjectReworkRespVO()));
        PageResult<ProjectAcceptanceRespVO> page = new PageResult<>(Collections.emptyList(), 3L);
        assertSame(page, assembler.fillAcceptance(page));
        assertEquals(3L, page.getTotal());
        List<ProjectAcceptanceApplicationRespVO> empty = Collections.emptyList();
        assertSame(empty, assembler.fillApplication(empty));
        verifyNoInteractions(processTaskMapper, acceptanceRecordMapper, reworkRecordMapper, adminUserApi);
    }

    @Test
    void relatedQueryFailureIsNotReportedAsMissingName() {
        ProjectReworkRespVO response = new ProjectReworkRespVO();
        response.setAcceptanceId(20L);
        IllegalStateException failure = new IllegalStateException("query failed");
        when(acceptanceRecordMapper.selectBatchIds(Collections.singletonList(20L))).thenThrow(failure);
        assertSame(failure, assertThrows(IllegalStateException.class, () -> assembler.fillRework(response)));
    }

    @Test
    void applicationControllerDetailAndPageUseTheAssembler() {
        ProjectAcceptanceApplicationService service = mock(ProjectAcceptanceApplicationService.class);
        ProjectAcceptanceApplicationController controller = new ProjectAcceptanceApplicationController();
        wireController(controller);
        ReflectionTestUtils.setField(controller, "applicationService", service);
        ProjectAcceptanceApplicationDO record = ProjectAcceptanceApplicationDO.builder()
                .id(100L).sourceAcceptanceId(20L).build();
        when(service.validateApplication(100L)).thenReturn(record);
        ProjectAcceptanceApplicationPageReqVO query = new ProjectAcceptanceApplicationPageReqVO();
        when(service.getApplicationPage(query)).thenReturn(new PageResult<>(Collections.singletonList(record), 7L));
        when(acceptanceRecordMapper.selectBatchIds(Collections.singletonList(20L)))
                .thenReturn(Collections.singletonList(acceptance(20L, "YS-20")));

        assertEquals("YS-20", controller.get(100L).getData().getSourceAcceptanceNo());
        PageResult<ProjectAcceptanceApplicationRespVO> page = controller.page(query).getData();
        assertEquals(7L, page.getTotal());
        assertEquals("YS-20", page.getList().get(0).getSourceAcceptanceNo());
    }

    @Test
    void pcAndMobileAcceptanceDetailAndPageUseTheAssembler() {
        ProjectAcceptanceService service = mock(ProjectAcceptanceService.class);
        ProjectAcceptanceController pc = new ProjectAcceptanceController();
        ProjectMobileAcceptanceController mobile = new ProjectMobileAcceptanceController();
        wireController(pc);
        wireController(mobile);
        ReflectionTestUtils.setField(pc, "projectAcceptanceService", service);
        ReflectionTestUtils.setField(mobile, "acceptanceService", service);
        ProjectAcceptanceRecordDO record = acceptance(100L, "YS-100");
        record.setSourceAcceptanceId(20L);
        when(service.validateAcceptanceRecord(100L)).thenReturn(record);
        ProjectAcceptancePageReqVO query = new ProjectAcceptancePageReqVO();
        when(service.getAcceptanceRecordPage(query)).thenReturn(new PageResult<>(Collections.singletonList(record), 9L));
        when(acceptanceRecordMapper.selectBatchIds(Collections.singletonList(20L)))
                .thenReturn(Collections.singletonList(acceptance(20L, "YS-20")));

        assertEquals("YS-20", pc.getAcceptanceRecord(100L).getData().getSourceAcceptanceNo());
        assertEquals("YS-20", mobile.getAcceptanceRecord(100L).getData().getSourceAcceptanceNo());
        PageResult<ProjectAcceptanceRespVO> pcPage = pc.getAcceptanceRecordPage(query).getData();
        PageResult<ProjectAcceptanceRespVO> mobilePage = mobile.getAcceptanceRecordPage(query).getData();
        assertEquals("YS-20", pcPage.getList().get(0).getSourceAcceptanceNo());
        assertEquals("YS-20", mobilePage.getList().get(0).getSourceAcceptanceNo());
        assertEquals(9L, pcPage.getTotal());
        assertEquals(9L, mobilePage.getTotal());
    }

    @Test
    void pcAndMobileReworkDetailAndPageUseTheAssembler() {
        ProjectReworkService service = mock(ProjectReworkService.class);
        ProjectReworkController pc = new ProjectReworkController();
        ProjectMobileReworkController mobile = new ProjectMobileReworkController();
        wireController(pc);
        wireController(mobile);
        ReflectionTestUtils.setField(pc, "projectReworkService", service);
        ReflectionTestUtils.setField(mobile, "reworkService", service);
        ProjectReworkRecordDO record = ProjectReworkRecordDO.builder().id(100L).acceptanceId(20L).build();
        when(service.validateReworkRecord(100L)).thenReturn(record);
        ProjectReworkPageReqVO query = new ProjectReworkPageReqVO();
        when(service.getReworkRecordPage(query)).thenReturn(new PageResult<>(Collections.singletonList(record), 5L));
        when(acceptanceRecordMapper.selectBatchIds(Collections.singletonList(20L)))
                .thenReturn(Collections.singletonList(acceptance(20L, "YS-20")));

        assertEquals("YS-20", pc.getReworkRecord(100L).getData().getAcceptanceNo());
        assertEquals("YS-20", mobile.getReworkRecord(100L).getData().getAcceptanceNo());
        PageResult<ProjectReworkRespVO> pcPage = pc.getReworkRecordPage(query).getData();
        PageResult<ProjectReworkRespVO> mobilePage = mobile.getReworkRecordPage(query).getData();
        assertEquals("YS-20", pcPage.getList().get(0).getAcceptanceNo());
        assertEquals("YS-20", mobilePage.getList().get(0).getAcceptanceNo());
        assertEquals(5L, pcPage.getTotal());
        assertEquals(5L, mobilePage.getTotal());
    }

    private void wireController(Object controller) {
        ReflectionTestUtils.setField(controller, "qualityResponseAssembler", assembler);
        ReflectionTestUtils.setField(controller, "projectNameAssembler", new ProjectResponseNameAssembler());
    }

    private ProjectAcceptanceApplicationRespVO application() {
        ProjectAcceptanceApplicationRespVO response = new ProjectAcceptanceApplicationRespVO();
        response.setId(100L);
        response.setProcessTaskId(10L);
        response.setSourceAcceptanceId(20L);
        response.setAcceptanceRecordId(21L);
        response.setReworkId(30L);
        response.setApplicantUserId(40L);
        response.setInspectorUserId(41L);
        response.setApplyTime(LocalDateTime.of(2026, 8, 30, 9, 0));
        response.setInspectTime(LocalDateTime.of(2026, 8, 31, 10, 0));
        response.setStatus("rework_pending");
        response.setResult("mixed");
        response.setBatchQty(new BigDecimal("10.0000"));
        response.setQualifiedQty(new BigDecimal("8.0000"));
        response.setUnqualifiedQty(new BigDecimal("2.0000"));
        return response;
    }

    private ProjectAcceptanceRecordDO acceptance(Long id, String number) {
        return ProjectAcceptanceRecordDO.builder().id(id).acceptanceNo(number).build();
    }

    private AdminUserRespDTO user(Long id, String name) {
        AdminUserRespDTO user = new AdminUserRespDTO();
        user.setId(id);
        user.setNickname(name);
        return user;
    }
}
