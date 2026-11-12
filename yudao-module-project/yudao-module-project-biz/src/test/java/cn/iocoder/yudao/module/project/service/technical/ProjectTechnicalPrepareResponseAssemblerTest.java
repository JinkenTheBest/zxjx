package cn.iocoder.yudao.module.project.service.technical;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.controller.admin.technical.vo.ProjectTechnicalPrepareRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.operationlog.ProjectOperationLogDO;
import cn.iocoder.yudao.module.project.dal.mysql.operationlog.ProjectOperationLogMapper;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class ProjectTechnicalPrepareResponseAssemblerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectTechnicalPrepareResponseAssembler assembler;
    @Mock
    private AdminUserApi adminUserApi;
    @Mock
    private ProjectOperationLogMapper projectOperationLogMapper;

    @Mock
    private cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper projectBaseMapper;
    @Mock
    private cn.iocoder.yudao.module.project.service.customer.ProjectCustomerAssociationService customerAssociationService;

    @Test
    void fillProjectFactsWithoutOwnerAndBatchOnlyVisibleProjects() {
        ProjectTechnicalPrepareRespVO a = new ProjectTechnicalPrepareRespVO();
        a.setProjectId(10L);
        ProjectTechnicalPrepareRespVO b = new ProjectTechnicalPrepareRespVO();
        b.setProjectId(11L);
        cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO project =
                cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO.builder()
                .id(10L).projectCode("P-10").projectName("项目甲").projectType("REPAIR")
                .customerName("旧名").productQty(new java.math.BigDecimal("12.50")).build();
        when(projectBaseMapper.selectBatchIds(Arrays.asList(10L, 11L))).thenReturn(Collections.singletonList(project));
        org.mockito.Mockito.doAnswer(call -> { project.setCustomerName("客户新名"); return null; })
                .when(customerAssociationService).fillProjectNames(Collections.singletonList(project));
        assembler.fill(Arrays.asList(a, b));
        assertEquals("P-10", a.getProjectCode());
        assertEquals("项目甲", a.getProjectName());
        assertEquals("REPAIR", a.getProjectType());
        assertEquals("客户新名", a.getCustomerName());
        assertEquals(new java.math.BigDecimal("12.50"), a.getProductQty());
        assertNull(b.getProjectCode());
        assertNull(b.getCustomerName());
        verify(projectBaseMapper).selectBatchIds(Arrays.asList(10L, 11L));
        verifyNoInteractions(adminUserApi);
    }

    @BeforeEach
    void setTenant() {
        TenantContextHolder.setTenantId(1L);
    }

    @AfterEach
    void clearTenant() {
        TenantContextHolder.clear();
    }

    @Test
    void fill_batchesBothRolesAndPreservesActualReviewFields() {
        ProjectTechnicalPrepareRespVO first = response(100L);
        ProjectTechnicalPrepareRespVO second = response(101L);
        Map<Long, AdminUserRespDTO> users = new HashMap<>();
        users.put(10L, new AdminUserRespDTO().setId(10L).setNickname("技术负责人"));
        users.put(20L, new AdminUserRespDTO().setId(20L).setNickname("实际确认人"));
        when(adminUserApi.getUserMap(Arrays.asList(10L, 20L))).thenReturn(users);

        assembler.fill(Arrays.asList(first, second));

        assertEquals(100L, first.getId());
        assertEquals(101L, second.getId());
        for (ProjectTechnicalPrepareRespVO row : Arrays.asList(first, second)) {
            assertEquals("技术负责人", row.getTechnicalOwnerUserName());
            assertEquals("实际确认人", row.getConfirmUserName());
            assertEquals(10L, row.getTechnicalOwnerUserId());
            assertEquals(20L, row.getConfirmUserId());
            assertEquals(LocalDateTime.of(2026, 8, 31, 9, 30), row.getConfirmTime());
            assertEquals("资料不完整", row.getReturnReason());
            assertEquals("单据备注，不是审核意见", row.getRemark());
            assertEquals("returned", row.getStatus());
            assertEquals("项目名称", row.getProjectName());
        }
        verify(adminUserApi).getUserMap(Arrays.asList(10L, 20L));
        verifyNoMoreInteractions(adminUserApi);
    }

    @Test
    void fill_nullConfirmationDoesNotInventReviewerOrTime() {
        ProjectTechnicalPrepareRespVO row = new ProjectTechnicalPrepareRespVO();
        row.setTechnicalOwnerUserId(10L);
        row.setRemark("普通备注");
        when(adminUserApi.getUserMap(Collections.singletonList(10L)))
                .thenReturn(Collections.singletonMap(10L, new AdminUserRespDTO().setId(10L).setNickname("张工")));

        assembler.fill(Collections.singletonList(row));

        assertEquals("张工", row.getTechnicalOwnerUserName());
        assertNull(row.getConfirmUserName());
        assertNull(row.getConfirmUserId());
        assertNull(row.getConfirmTime());
        assertNull(row.getReturnReason());
        assertNull(row.getConfirmReason());
        assertEquals("普通备注", row.getRemark());
        verifyNoInteractions(projectOperationLogMapper);
    }

    @Test
    void fill_missingUsersKeepNamesAbsentAndOriginalIds() {
        ProjectTechnicalPrepareRespVO row = response(100L);
        when(adminUserApi.getUserMap(Arrays.asList(10L, 20L))).thenReturn(Collections.emptyMap());

        assembler.fill(Collections.singletonList(row));

        assertNull(row.getTechnicalOwnerUserName());
        assertNull(row.getConfirmUserName());
        assertEquals(10L, row.getTechnicalOwnerUserId());
        assertEquals(20L, row.getConfirmUserId());
    }

    @Test
    void fill_emptyOrUnassociatedRowsDoNotQuery() {
        assembler.fill(Collections.emptyList());
        assembler.fill(Collections.singletonList(new ProjectTechnicalPrepareRespVO()));

        verifyNoInteractions(adminUserApi, projectOperationLogMapper);
    }

    @Test
    void fill_lookupFailureIsNotHidden() {
        IllegalStateException failure = new IllegalStateException("user lookup failed");
        when(adminUserApi.getUserMap(Arrays.asList(10L, 20L))).thenThrow(failure);

        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> assembler.fill(Collections.singletonList(response(100L)))));
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void fill_confirmationReasonUsesExactBatchAndPersistedSnapshot() {
        ProjectTechnicalPrepareRespVO first = response(100L);
        ProjectTechnicalPrepareRespVO second = response(101L);
        ProjectTechnicalPrepareRespVO duplicate = response(100L);
        LocalDateTime firstSnapshotTime = first.getConfirmTime().withNano(800_000_000);
        first.setConfirmTime(first.getConfirmTime().plusSeconds(1));
        duplicate.setConfirmTime(first.getConfirmTime());
        ProjectOperationLogDO firstLog = confirmLog(1L, first, firstSnapshotTime, "本次真实确认意见");
        ProjectOperationLogDO secondLog = confirmLog(2L, second,
                second.getConfirmTime().withNano(200_000_000), "另一单确认意见");
        ProjectOperationLogDO.SnapshotTypeHandler handler = new ProjectOperationLogDO.SnapshotTypeHandler(Map.class);
        firstLog.setAfterSnapshot((Map<String, Object>) handler.parse(handler.toJson(firstLog.getAfterSnapshot())));
        when(projectOperationLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(firstLog, secondLog));

        assembler.fill(Arrays.asList(first, second, duplicate));

        assertEquals("本次真实确认意见", first.getConfirmReason());
        assertEquals("本次真实确认意见", duplicate.getConfirmReason());
        assertEquals("另一单确认意见", second.getConfirmReason());
        assertEquals("单据备注，不是审核意见", first.getRemark());
        assertEquals("资料不完整", first.getReturnReason());
        ArgumentCaptor<QueryWrapper> queryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(projectOperationLogMapper).selectList(queryCaptor.capture());
        QueryWrapper query = queryCaptor.getValue();
        assertTrue(query.getSqlSegment().contains("object_code ="));
        assertTrue(query.getSqlSegment().contains("action_type ="));
        assertTrue(query.getSqlSegment().contains("tenant_id ="));
        assertTrue(query.getSqlSegment().contains("biz_id IN"));
        List<Object> parameters = new java.util.ArrayList<>(query.getParamNameValuePairs().values());
        assertTrue(parameters.containsAll(Arrays.asList("project_technical_prepare", "technical_confirm", 1L, 100L, 101L)));
        assertEquals(1, Collections.frequency(parameters, 100L));
        verifyNoMoreInteractions(projectOperationLogMapper);
    }

    @Test
    @SuppressWarnings("unchecked")
    void fill_confirmationReasonRejectsOtherObjectActionDocumentOperatorAndRound() {
        ProjectTechnicalPrepareRespVO row = response(100L);
        ProjectOperationLogDO wrongObject = confirmLog(1L, row, row.getConfirmTime(), "项目日志")
                .setObjectCode("project");
        ProjectOperationLogDO wrongAction = confirmLog(2L, row, row.getConfirmTime(), "退回意见")
                .setActionType("technical_return");
        ProjectOperationLogDO wrongDocument = confirmLog(3L, row, row.getConfirmTime(), "其他单据")
                .setBizId(999L);
        ProjectOperationLogDO wrongProject = confirmLog(4L, row, row.getConfirmTime(), "其他项目")
                .setProjectId(999L);
        ProjectOperationLogDO wrongOperator = confirmLog(5L, row, row.getConfirmTime(), "其他确认人")
                .setOperatorUserId(21L);
        ProjectOperationLogDO previousRound = confirmLog(6L, row, row.getConfirmTime().minusDays(1), "旧轮次意见");
        ProjectOperationLogDO missingSnapshot = confirmLog(7L, row, row.getConfirmTime(), "缺快照")
                .setAfterSnapshot(null);
        ProjectOperationLogDO wrongSnapshot = confirmLog(8L, row, row.getConfirmTime(), "快照确认人不符");
        wrongSnapshot.getAfterSnapshot().put("confirmUserId", 21L);
        when(projectOperationLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                wrongObject, wrongAction, wrongDocument, wrongProject, wrongOperator, previousRound,
                missingSnapshot, wrongSnapshot));

        assembler.fill(Collections.singletonList(row));

        assertNull(row.getConfirmReason());
        assertEquals("单据备注，不是审核意见", row.getRemark());
        assertEquals("资料不完整", row.getReturnReason());
    }

    @Test
    @SuppressWarnings("unchecked")
    void fill_ambiguousConfirmationsDoNotSelectAnArbitraryReason() {
        ProjectTechnicalPrepareRespVO row = response(100L);
        when(projectOperationLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                confirmLog(1L, row, row.getConfirmTime().withNano(100_000_000), "轮次一"),
                confirmLog(2L, row, row.getConfirmTime().withNano(200_000_000), "轮次二")));

        assertThrows(IllegalStateException.class, () -> assembler.fill(Collections.singletonList(row)));
        assertNull(row.getConfirmReason());
    }

    @Test
    @SuppressWarnings("unchecked")
    void fill_logLookupFailureIsNotHidden() {
        IllegalStateException failure = new IllegalStateException("log lookup failed");
        when(projectOperationLogMapper.selectList(any(QueryWrapper.class))).thenThrow(failure);

        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> assembler.fill(Collections.singletonList(response(100L)))));
    }

    @Test
    @SuppressWarnings("unchecked")
    void fill_emptyCurrentReasonDoesNotBorrowFromPreviousConfirmation() {
        ProjectTechnicalPrepareRespVO row = response(100L);
        when(projectOperationLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                confirmLog(1L, row, row.getConfirmTime().minusDays(1), "旧轮次意见"),
                confirmLog(2L, row, row.getConfirmTime(), null)));

        assembler.fill(Collections.singletonList(row));

        assertNull(row.getConfirmReason());
        assertEquals("单据备注，不是审核意见", row.getRemark());
        assertEquals("资料不完整", row.getReturnReason());
    }

    @Test
    @SuppressWarnings("unchecked")
    void fill_malformedSnapshotTimeIsNotHidden() {
        ProjectTechnicalPrepareRespVO row = response(100L);
        ProjectOperationLogDO log = confirmLog(1L, row, row.getConfirmTime(), "真实意见");
        log.getAfterSnapshot().put("confirmTime", "invalid-time");
        when(projectOperationLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(log));

        assertThrows(IllegalArgumentException.class, () -> assembler.fill(Collections.singletonList(row)));
        assertNull(row.getConfirmReason());
    }

    private ProjectOperationLogDO confirmLog(Long id, ProjectTechnicalPrepareRespVO response,
            LocalDateTime snapshotTime, String reason) {
        Map<String, Object> snapshot = new HashMap<>();
        snapshot.put("id", response.getId());
        snapshot.put("projectId", response.getProjectId());
        snapshot.put("status", "confirmed");
        snapshot.put("confirmUserId", response.getConfirmUserId());
        snapshot.put("confirmTime", snapshotTime);
        return ProjectOperationLogDO.builder().id(id).objectCode("project_technical_prepare")
                .actionType("technical_confirm").bizId(response.getId()).projectId(response.getProjectId())
                .operatorUserId(response.getConfirmUserId()).reason(reason).afterSnapshot(snapshot).build();
    }

    private ProjectTechnicalPrepareRespVO response(Long id) {
        ProjectTechnicalPrepareRespVO row = new ProjectTechnicalPrepareRespVO();
        row.setId(id);
        row.setProjectId(500L);
        row.setProjectName("项目名称");
        row.setTechnicalOwnerUserId(10L);
        row.setConfirmUserId(20L);
        row.setConfirmTime(LocalDateTime.of(2026, 8, 31, 9, 30));
        row.setReturnReason("资料不完整");
        row.setRemark("单据备注，不是审核意见");
        row.setStatus("returned");
        return row;
    }
}
