package cn.iocoder.yudao.module.project.service.trace;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.dal.dataobject.delivery.ProjectDeliverySignoffDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductInboundDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductInboundItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductOutboundDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductOutboundItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessHandoverReviewDO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceRecordDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectReworkRecordDO;
import cn.iocoder.yudao.module.project.dal.mysql.delivery.ProjectDeliverySignoffMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductInboundItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductInboundMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductOutboundItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductOutboundMapper;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessHandoverReviewMapper;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceRecordMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectReworkRecordMapper;
import cn.iocoder.yudao.module.project.service.trace.dto.ProjectQualityTraceEventDTO;
import cn.iocoder.yudao.module.project.service.trace.dto.ProjectQualityTraceItemDTO;
import cn.iocoder.yudao.module.project.service.trace.dto.ProjectQualityTraceQueryDTO;
import cn.iocoder.yudao.module.project.service.trace.dto.ProjectQualityTraceResultDTO;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.QUALITY_TRACE_CONDITION_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.QUALITY_TRACE_RELATION_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.QUALITY_TRACE_RESULT_TOO_LARGE;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectQualityTraceServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectQualityTraceServiceImpl service;

    @Mock
    private ProjectBaseMapper projectBaseMapper;
    @Mock
    private ProjectProcessTaskMapper projectProcessTaskMapper;
    @Mock
    private ProjectProcessHandoverReviewMapper projectProcessHandoverReviewMapper;
    @Mock
    private ProjectAcceptanceRecordMapper projectAcceptanceRecordMapper;
    @Mock
    private ProjectReworkRecordMapper projectReworkRecordMapper;
    @Mock
    private ProjectProductInboundMapper projectProductInboundMapper;
    @Mock
    private ProjectProductInboundItemMapper projectProductInboundItemMapper;
    @Mock
    private ProjectProductOutboundMapper projectProductOutboundMapper;
    @Mock
    private ProjectProductOutboundItemMapper projectProductOutboundItemMapper;
    @Mock
    private ProjectDeliverySignoffMapper projectDeliverySignoffMapper;

    @Mock
    private cn.iocoder.yudao.module.project.service.customer.ProjectCustomerAssociationService customerAssociationService;

    @Test
    void shouldFilterAndDisplayCurrentCustomerNameAfterRename() {
        ProjectBaseDO project = project();
        project.setCustomerId(90L);
        project.setCustomerName("旧项目文本");
        when(projectBaseMapper.selectListByIds(Collections.singleton(10L)))
                .thenReturn(Collections.singletonList(project));
        cn.iocoder.yudao.module.project.service.customer.ProjectCustomerAssociationService actual =
                new cn.iocoder.yudao.module.project.service.customer.ProjectCustomerAssociationService();
        cn.iocoder.yudao.module.project.dal.mysql.customer.ProjectCustomerMapper customers =
                org.mockito.Mockito.mock(cn.iocoder.yudao.module.project.dal.mysql.customer.ProjectCustomerMapper.class);
        org.springframework.test.util.ReflectionTestUtils.setField(actual, "customerMapper", customers);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "customerAssociationService", actual);
        when(customers.selectList(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class)))
                .thenReturn(Collections.singletonList(cn.iocoder.yudao.module.project.dal.dataobject.customer.ProjectCustomerDO
                        .builder().id(90L).customerName("客户新名称").build()));
        cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.setTenantId(1L);
        try {
            ProjectQualityTraceQueryDTO query = ProjectQualityTraceQueryDTO.builder()
                    .projectId(10L).customerName("客户新名称").build();
            PageResult<ProjectQualityTraceResultDTO> result = service.queryQualityTrace(query);
            assertEquals(1L, result.getTotal());
            assertEquals("客户新名称", result.getList().get(0).getCustomerName());
            query.setCustomerName("旧项目文本");
            assertEquals(0L, service.queryQualityTrace(query).getTotal());
        } finally {
            cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.clear();
        }
    }

    @Test
    void shouldBuildChronologicalTraceFromExistingFacts() {
        ProjectQualityTraceQueryDTO query = ProjectQualityTraceQueryDTO.builder().projectId(10L).build();
        when(projectBaseMapper.selectListByIds(Collections.singleton(10L)))
                .thenReturn(Collections.singletonList(project()));
        stubCompleteProjectFacts();

        PageResult<ProjectQualityTraceResultDTO> result = service.queryQualityTrace(query);

        assertEquals(1L, result.getTotal());
        assertEquals(10L, result.getList().get(0).getProjectId());
        assertEquals("Pump", result.getList().get(0).getProductName());
        assertEquals(Arrays.asList(
                        "process_task", "process_task", "handover", "acceptance", "rework", "acceptance",
                        "rework", "acceptance", "inbound", "inbound", "outbound", "signoff"),
                result.getList().get(0).getEvents().stream().map(ProjectQualityTraceEventDTO::getEventType)
                        .collect(Collectors.toList()));
        assertEquals("ACC-3", result.getList().get(0).getEvents().get(7).getEventNo());
        assertEquals(Arrays.asList(11L, 12L),
                result.getList().get(0).getEvents().get(2).getProcessTaskIds());
        assertEquals(101L, result.getList().get(0).getEvents().get(5).getSourceAcceptanceId());
        assertEquals(102L, result.getList().get(0).getEvents().get(4).getVerifyAcceptanceId());
        assertEquals(new BigDecimal("40.0000"), result.getList().get(0).getEvents().get(8).getQuantity());
        assertEquals(new BigDecimal("60.0000"), result.getList().get(0).getEvents().get(9).getQuantity());
        ProjectQualityTraceItemDTO inboundItem = result.getList().get(0).getEvents().get(8).getItems().get(0);
        assertEquals(1501L, inboundItem.getItemId());
        assertEquals(103L, inboundItem.getAcceptanceId());
        assertEquals(301L, inboundItem.getMaterialId());
        assertEquals(new BigDecimal("40.0000"), inboundItem.getQuantity());
        assertEquals(601L, result.getList().get(0).getEvents().get(11).getOutboundId());
        assertEquals(Boolean.FALSE, result.getList().get(0).getOutboundBatchLinked());
    }

    @Test
    void shouldFailClosedBeforeReadingChildFactsWhenProjectIsForbidden() {
        ProjectQualityTraceQueryDTO query = ProjectQualityTraceQueryDTO.builder().projectId(99L).build();
        when(projectBaseMapper.selectListByIds(Collections.singleton(99L))).thenReturn(Collections.emptyList());

        assertServiceException(() -> service.queryQualityTrace(query), PROJECT_NOT_EXISTS);

        verify(projectProcessTaskMapper, never()).selectListByProjectIdForQualityTrace(any());
        verify(projectAcceptanceRecordMapper, never()).selectListByProjectId(any());
        verify(projectProductInboundMapper, never()).selectListByProjectId(any());
        verify(projectProductOutboundMapper, never()).selectListByProjectId(any());
    }

    @Test
    void shouldRejectUnboundedTraceQuery() {
        assertServiceException(() -> service.queryQualityTrace(ProjectQualityTraceQueryDTO.builder().build()),
                QUALITY_TRACE_CONDITION_INVALID);
        verify(projectBaseMapper, never()).selectPageForQualityTrace(any(), any(), any());
    }

    @Test
    void shouldRejectBrokenCrossFactRelation() {
        ProjectQualityTraceQueryDTO query = ProjectQualityTraceQueryDTO.builder().projectId(10L).build();
        when(projectBaseMapper.selectListByIds(Collections.singleton(10L)))
                .thenReturn(Collections.singletonList(project()));
        stubCompleteProjectFacts();
        when(projectProcessTaskMapper.selectListByProjectIdForQualityTrace(10L))
                .thenReturn(Collections.singletonList(task(11L)));
        org.mockito.Mockito.reset(projectProductInboundItemMapper, projectProductOutboundItemMapper);

        assertServiceException(() -> service.queryQualityTrace(query), QUALITY_TRACE_RELATION_INVALID);
    }

    @Test
    void shouldHideWhetherExactLocatorExists() {
        when(projectAcceptanceRecordMapper.selectByAcceptanceNo("UNKNOWN")).thenReturn(null);

        assertServiceException(() -> service.queryQualityTrace(
                ProjectQualityTraceQueryDTO.builder().acceptanceNo("UNKNOWN").build()), PROJECT_NOT_EXISTS);

        when(projectAcceptanceRecordMapper.selectByAcceptanceNo("OTHER-PROJECT"))
                .thenReturn(ProjectAcceptanceRecordDO.builder().projectId(20L).build());
        assertServiceException(() -> service.queryQualityTrace(ProjectQualityTraceQueryDTO.builder()
                .projectId(10L).acceptanceNo("OTHER-PROJECT").build()), PROJECT_NOT_EXISTS);
    }

    @Test
    void shouldRejectUnsafeOrOversizedFuzzyQuery() {
        assertServiceException(() -> service.queryQualityTrace(
                ProjectQualityTraceQueryDTO.builder().productName("%").build()),
                QUALITY_TRACE_CONDITION_INVALID);
        assertServiceException(() -> service.queryQualityTrace(
                ProjectQualityTraceQueryDTO.builder().customerName("_x").build()),
                QUALITY_TRACE_CONDITION_INVALID);
        assertServiceException(() -> service.queryQualityTrace(
                ProjectQualityTraceQueryDTO.builder().productName("Pump").pageSize(21).build()),
                QUALITY_TRACE_CONDITION_INVALID);
    }

    @Test
    void shouldRejectInconsistentReworkChain() {
        ProjectQualityTraceQueryDTO query = ProjectQualityTraceQueryDTO.builder().projectId(10L).build();
        when(projectBaseMapper.selectListByIds(Collections.singleton(10L)))
                .thenReturn(Collections.singletonList(project()));
        stubCompleteProjectFacts();
        when(projectReworkRecordMapper.selectListByProjectIdForQualityTrace(10L))
                .thenReturn(Arrays.asList(rework(201L, "RW-1", 101L, 103L, 1,
                                LocalDateTime.of(2026, 7, 4, 10, 0)),
                        rework(202L, "RW-2", 102L, 103L, 2,
                                LocalDateTime.of(2026, 7, 6, 10, 0))));
        org.mockito.Mockito.reset(projectProductInboundItemMapper, projectProductOutboundItemMapper);

        assertServiceException(() -> service.queryQualityTrace(query), QUALITY_TRACE_RELATION_INVALID);
    }

    @Test
    void shouldRejectTraceLargerThanHardLimit() {
        ProjectQualityTraceQueryDTO query = ProjectQualityTraceQueryDTO.builder().projectId(10L).build();
        when(projectBaseMapper.selectListByIds(Collections.singleton(10L)))
                .thenReturn(Collections.singletonList(project()));
        stubCompleteProjectFacts();
        List<ProjectProcessTaskDO> tasks = new java.util.ArrayList<>(Collections.nCopies(10000, task(11L)));
        tasks.add(task(12L));
        when(projectProcessTaskMapper.selectListByProjectIdForQualityTrace(10L)).thenReturn(tasks);
        org.mockito.Mockito.reset(projectProductInboundItemMapper, projectProductOutboundItemMapper);

        assertServiceException(() -> service.queryQualityTrace(query), QUALITY_TRACE_RESULT_TOO_LARGE);
    }

    @Test
    void shouldRejectAggregateTraceLargerThanRequestLimit() {
        ProjectQualityTraceQueryDTO query = ProjectQualityTraceQueryDTO.builder().productName("Pump").build();
        when(projectBaseMapper.selectPageForQualityTrace(any(), eq("Pump"), eq(null)))
                .thenReturn(new PageResult<>(Arrays.asList(project(), project()), 2L));
        stubCompleteProjectFacts();
        List<ProjectProcessTaskDO> tasks = new java.util.ArrayList<>(Collections.nCopies(5999, task(11L)));
        tasks.add(task(12L));
        when(projectProcessTaskMapper.selectListByProjectIdForQualityTrace(10L)).thenReturn(tasks);

        assertServiceException(() -> service.queryQualityTrace(query), QUALITY_TRACE_RESULT_TOO_LARGE);
    }

    @Test
    void shouldUseRepeatableReadOnlyTransaction() throws Exception {
        Transactional transactional = ProjectQualityTraceServiceImpl.class
                .getMethod("queryQualityTrace", ProjectQualityTraceQueryDTO.class)
                .getAnnotation(Transactional.class);

        assertTrue(transactional.readOnly());
        assertEquals(Isolation.REPEATABLE_READ, transactional.isolation());
    }

    private void stubCompleteProjectFacts() {
        when(projectProcessTaskMapper.selectListByProjectIdForQualityTrace(10L))
                .thenReturn(Arrays.asList(task(11L), task(12L)));
        when(projectProcessHandoverReviewMapper.selectListByProjectId(10L))
                .thenReturn(Collections.singletonList(handover()));
        when(projectAcceptanceRecordMapper.selectListByProjectId(10L))
                .thenReturn(Arrays.asList(acceptance(101L, "ACC-1", LocalDate.of(2026, 7, 3), null, null),
                        acceptance(102L, "ACC-2", LocalDate.of(2026, 7, 5), 101L, 201L),
                        acceptance(103L, "ACC-3", LocalDate.of(2026, 7, 7), 102L, 202L)));
        when(projectReworkRecordMapper.selectListByProjectIdForQualityTrace(10L))
                .thenReturn(Arrays.asList(rework(201L, "RW-1", 101L, 102L, 1,
                                LocalDateTime.of(2026, 7, 4, 10, 0)),
                        rework(202L, "RW-2", 102L, 103L, 2,
                                LocalDateTime.of(2026, 7, 6, 10, 0))));
        when(projectProductInboundMapper.selectListByProjectId(10L))
                .thenReturn(Arrays.asList(inbound(501L, "IN-1", "40.0000", LocalDateTime.of(2026, 7, 8, 9, 0)),
                        inbound(502L, "IN-2", "60.0000", LocalDateTime.of(2026, 7, 9, 9, 0))));
        when(projectProductInboundItemMapper.selectListByInboundIds(Arrays.asList(501L, 502L)))
                .thenReturn(Arrays.asList(inboundItem(501L, 103L), inboundItem(502L, 103L)));
        when(projectProductOutboundMapper.selectListByProjectId(10L))
                .thenReturn(Collections.singletonList(outbound()));
        when(projectProductOutboundItemMapper.selectListByOutboundIds(Collections.singletonList(601L)))
                .thenReturn(Collections.singletonList(outboundItem()));
        when(projectDeliverySignoffMapper.selectListByProjectId(10L))
                .thenReturn(Collections.singletonList(signoff()));
    }

    private ProjectBaseDO project() {
        return ProjectBaseDO.builder().id(10L).projectCode("P-10").projectName("Pump project")
                .productName("Pump").specModel("PX-1").customerName("Customer A").build();
    }

    private ProjectProcessTaskDO task(Long id) {
        return ProjectProcessTaskDO.builder().id(id).projectId(10L).processCode(id == 11L ? "WELD" : "PAINT")
                .processName("Welding").status("completed")
                .startTime(LocalDateTime.of(2026, 7, 1, id == 11L ? 8 : 9, 0)).build();
    }

    private ProjectProcessHandoverReviewDO handover() {
        return ProjectProcessHandoverReviewDO.builder().id(21L).projectId(10L).previousTaskId(11L)
                .nextTaskId(12L).reviewRound(1).status("approved")
                .submittedAt(LocalDateTime.of(2026, 7, 2, 9, 0)).build();
    }

    private ProjectAcceptanceRecordDO acceptance(Long id, String no, LocalDate date,
            Long sourceAcceptanceId, Long reworkId) {
        return ProjectAcceptanceRecordDO.builder().id(id).acceptanceNo(no).projectId(10L).processTaskId(11L)
                .sourceAcceptanceId(sourceAcceptanceId).reworkId(reworkId).acceptanceDate(date)
                .status("qualified").result("qualified").batchQty(new BigDecimal("100.0000"))
                .qualifiedQty(new BigDecimal("100.0000")).unqualifiedQty(BigDecimal.ZERO).build();
    }

    private ProjectReworkRecordDO rework(Long id, String no, Long acceptanceId, Long verifyAcceptanceId,
            int roundNo, LocalDateTime startTime) {
        return ProjectReworkRecordDO.builder().id(id).reworkNo(no).projectId(10L).acceptanceId(acceptanceId)
                .verifyAcceptanceId(verifyAcceptanceId).roundNo(roundNo).status("completed")
                .reason("quality issue").startTime(startTime).build();
    }

    private ProjectProductInboundDO inbound(Long id, String no, String qty, LocalDateTime confirmTime) {
        return ProjectProductInboundDO.builder().id(id).inboundNo(no).projectId(10L)
                .totalQty(new BigDecimal(qty)).status("confirmed").confirmTime(confirmTime).build();
    }

    private ProjectProductInboundItemDO inboundItem(Long inboundId, Long acceptanceId) {
        return ProjectProductInboundItemDO.builder().id(inboundId + 1000).inboundId(inboundId)
                .acceptanceRecordId(acceptanceId).materialId(301L).productName("Pump")
                .qty(new BigDecimal("40.0000")).build();
    }

    private ProjectProductOutboundDO outbound() {
        return ProjectProductOutboundDO.builder().id(601L).outboundNo("OUT-1").projectId(10L)
                .customerName("Customer A").totalQty(new BigDecimal("100.0000")).status("confirmed")
                .confirmTime(LocalDateTime.of(2026, 7, 10, 9, 0)).build();
    }

    private ProjectProductOutboundItemDO outboundItem() {
        return ProjectProductOutboundItemDO.builder().id(1601L).outboundId(601L).materialId(301L)
                .productName("Pump").qty(new BigDecimal("100.0000")).build();
    }

    private ProjectDeliverySignoffDO signoff() {
        return ProjectDeliverySignoffDO.builder().id(701L).signoffNo("SIGN-1").projectId(10L)
                .outboundId(601L).customerName("Customer A").status("signed")
                .signoffDate(LocalDate.of(2026, 7, 11)).build();
    }

}
