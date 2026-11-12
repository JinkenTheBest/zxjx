package cn.iocoder.yudao.module.project.controller.admin.ledger;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.ledger.vo.ProjectCostLedgerPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.ledger.vo.ProjectCostLedgerRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostLedgerService;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostLedgerResponseAssembler;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostSourceNameQuery;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostApplyDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialRequisitionDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectReworkRecordDO;
import cn.iocoder.yudao.module.project.dal.dataobject.report.ProjectWorkReportDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostApplyMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectMaterialRequisitionMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectReworkRecordMapper;
import cn.iocoder.yudao.module.project.dal.mysql.report.ProjectWorkReportMapper;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingReconciliationMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

class ProjectCostLedgerControllerTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectCostLedgerController projectCostLedgerController;

    @Mock
    private ProjectCostLedgerService projectCostLedgerService;

    @Mock private ProjectBaseMapper projectBaseMapper;
    @Mock private ProjectCostApplyMapper costApplyMapper;
    @Mock private ProjectMaterialRequisitionMapper requisitionMapper;
    @Mock private ProjectReworkRecordMapper reworkMapper;
    @Mock private ProjectWorkReportMapper workReportMapper;
    @Mock private ProjectOutsourcingReconciliationMapper reconciliationMapper;

    @BeforeEach
    void setUpNames() {
        TenantContextHolder.setTenantId(1L);
        for (Class<?> type : Arrays.asList(ProjectCostApplyDO.class, ProjectMaterialRequisitionDO.class,
                ProjectReworkRecordDO.class, ProjectWorkReportDO.class, ProjectOutsourcingReconciliationDO.class)) {
            TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), type);
        }
        ProjectCostSourceNameQuery sourceNameQuery = new ProjectCostSourceNameQuery();
        ReflectionTestUtils.setField(sourceNameQuery, "costApplyMapper", costApplyMapper);
        ReflectionTestUtils.setField(sourceNameQuery, "requisitionMapper", requisitionMapper);
        ReflectionTestUtils.setField(sourceNameQuery, "reworkMapper", reworkMapper);
        ReflectionTestUtils.setField(sourceNameQuery, "workReportMapper", workReportMapper);
        ReflectionTestUtils.setField(sourceNameQuery, "reconciliationMapper", reconciliationMapper);
        ProjectCostLedgerResponseAssembler assembler = new ProjectCostLedgerResponseAssembler();
        ReflectionTestUtils.setField(assembler, "projectBaseMapper", projectBaseMapper);
        ReflectionTestUtils.setField(assembler, "sourceNameQuery", sourceNameQuery);
        ReflectionTestUtils.setField(projectCostLedgerController, "responseAssembler", assembler);
    }

    @AfterEach
    void clearTenant() {
        TenantContextHolder.clear();
    }

    @Test
    void testPhase2SourceMetadataIsAvailableToExistingLedgerPage() {
        ProjectCostLedgerPageReqVO query = new ProjectCostLedgerPageReqVO();
        ProjectCostLedgerDO ledger = ProjectCostLedgerDO.builder().id(101L).projectId(10L)
                .sourceType("repair_labor").sourceId(20L).sourceDocumentId(30L).personId(40L)
                .costType("labor").amount(new BigDecimal("400.00")).build();
        when(projectCostLedgerService.getCostLedgerPage(query))
                .thenReturn(new PageResult<>(Collections.singletonList(ledger), 1L));

        ProjectCostLedgerRespVO response = projectCostLedgerController.getCostLedgerPage(query)
                .getData().getList().get(0);
        java.util.Map<String, Object> fields = cn.hutool.core.bean.BeanUtil.beanToMap(response);

        assertEquals(30L, fields.get("sourceDocumentId"));
        assertEquals(40L, fields.get("personId"));
        assertEquals(new BigDecimal("400.00"), response.getAmount());
    }

    @Test
    void testGetCostLedgerPage() {
        ProjectCostLedgerPageReqVO pageReqVO = new ProjectCostLedgerPageReqVO();
        pageReqVO.setProjectId(10L);
        pageReqVO.setSourceType("cost_apply");
        pageReqVO.setSourceId(20L);
        pageReqVO.setCostType("transport");
        pageReqVO.setOccurDate(new LocalDate[] {LocalDate.of(2026, 7, 1), LocalDate.of(2026, 7, 31)});
        PageResult<ProjectCostLedgerDO> pageResult = new PageResult<>(
                Collections.singletonList(costLedgerDO()), 1L);
        when(projectCostLedgerService.getCostLedgerPage(eq(pageReqVO))).thenReturn(pageResult);
        when(projectBaseMapper.selectNamesByAuthorizedIds(Collections.singletonList(10L))).thenReturn(
                Collections.singletonList(ProjectBaseDO.builder().id(10L).projectName("检修项目").projectCode("XM01").build()));
        when(costApplyMapper.selectList(any(LambdaQueryWrapperX.class))).thenReturn(Collections.singletonList(
                ProjectCostApplyDO.builder().id(20L).applyNo("FY01").description("运输费用").build()));

        CommonResult<PageResult<ProjectCostLedgerRespVO>> result =
                projectCostLedgerController.getCostLedgerPage(pageReqVO);

        assertTrue(result.isSuccess());
        assertEquals(1L, result.getData().getTotal());
        ProjectCostLedgerRespVO respVO = result.getData().getList().get(0);
        assertEquals(100L, respVO.getId());
        assertEquals(10L, respVO.getProjectId());
        assertEquals("cost_apply", respVO.getSourceType());
        assertEquals(20L, respVO.getSourceId());
        assertEquals("检修项目", respVO.getProjectName());
        assertEquals("XM01", respVO.getProjectCode());
        assertEquals("FY01", respVO.getSourceNo());
        assertEquals("运输费用", respVO.getSourceDescription());
        assertEquals("transport", respVO.getCostType());
        assertEquals(new BigDecimal("128.50"), respVO.getAmount());
        assertEquals(LocalDate.of(2026, 7, 2), respVO.getOccurDate());
        assertEquals("repair freight", respVO.getRemark());
        assertEquals(LocalDateTime.of(2026, 7, 2, 9, 30), respVO.getCreateTime());
        verify(projectCostLedgerService).getCostLedgerPage(eq(pageReqVO));
    }

    @Test
    void testNamesAreBatchedBySourceAndKeepOrderAndPageTotal() {
        List<ProjectCostLedgerDO> ledgers = Arrays.asList(source("material_requisition", 20L),
                source("rework_record", 20L), source("work_report", 20L), source("work_report", 21L),
                source("outsourcing_reconciliation", 20L), source("outsourcing_reconciliation_reverse", 20L),
                source("material_requisition", 20L));
        when(requisitionMapper.selectList(any(LambdaQueryWrapperX.class))).thenReturn(Collections.singletonList(
                ProjectMaterialRequisitionDO.builder().id(20L).requisitionNo("LL01").reason("生产领料").build()));
        when(reworkMapper.selectList(any(LambdaQueryWrapperX.class))).thenReturn(Collections.singletonList(
                ProjectReworkRecordDO.builder().id(20L).reworkNo("FG01").reason("尺寸复修").build()));
        when(workReportMapper.selectList(any(LambdaQueryWrapperX.class))).thenReturn(Arrays.asList(
                ProjectWorkReportDO.builder().id(20L).reportContent("完成打磨").build(),
                ProjectWorkReportDO.builder().id(21L).reportDate(LocalDate.of(2026, 8, 31)).build()));
        when(reconciliationMapper.selectList(any(LambdaQueryWrapperX.class))).thenReturn(Collections.singletonList(
                ProjectOutsourcingReconciliationDO.builder().id(20L).reconciliationNo("DZ01").remark("阶段结算").build()));
        ProjectCostLedgerPageReqVO request = new ProjectCostLedgerPageReqVO();
        when(projectCostLedgerService.getCostLedgerPage(request)).thenReturn(new PageResult<>(ledgers, 90L));

        PageResult<ProjectCostLedgerRespVO> page = projectCostLedgerController.getCostLedgerPage(request).getData();

        assertEquals(90L, page.getTotal());
        List<ProjectCostLedgerRespVO> rows = page.getList();
        assertEquals(Arrays.asList("LL01", "FG01", null, null, "DZ01", "DZ01", "LL01"),
                rows.stream().map(ProjectCostLedgerRespVO::getSourceNo).collect(java.util.stream.Collectors.toList()));
        assertEquals("完成打磨", rows.get(2).getSourceDescription());
        assertEquals("2026-08-31 报工", rows.get(3).getSourceDescription());
        assertEquals("outsourcing_reconciliation_reverse", rows.get(5).getSourceType());
        for (int i = 0; i < rows.size(); i++) {
            assertEquals(ledgers.get(i).getSourceId(), rows.get(i).getSourceId());
            assertEquals(ledgers.get(i).getAmount(), rows.get(i).getAmount());
        }
        verify(requisitionMapper).selectList(any(LambdaQueryWrapperX.class));
        verify(reworkMapper).selectList(any(LambdaQueryWrapperX.class));
        verify(workReportMapper).selectList(any(LambdaQueryWrapperX.class));
        verify(reconciliationMapper).selectList(argThat((LambdaQueryWrapperX<ProjectOutsourcingReconciliationDO> query) -> {
            assertTrue(query.getSqlSegment().contains("tenant_id ="));
            assertTrue(query.getSqlSegment().contains("id IN"));
            assertEquals(2, query.getParamNameValuePairs().size());
            assertTrue(query.getParamNameValuePairs().containsValue(1L));
            assertTrue(query.getParamNameValuePairs().containsValue(20L));
            return true;
        }));
        verifyNoMoreInteractions(requisitionMapper, reworkMapper, workReportMapper, reconciliationMapper);
        verifyNoInteractions(costApplyMapper);
    }

    @Test
    void testMissingUnknownAndNullSourcesRemainEmpty() {
        ProjectCostLedgerPageReqVO request = new ProjectCostLedgerPageReqVO();
        when(projectCostLedgerService.getCostLedgerPage(request)).thenReturn(new PageResult<>(Arrays.asList(
                source("cost_apply", 999L), source("unknown", 20L), source(null, 20L), source("cost_apply", null)), 4L));

        for (ProjectCostLedgerRespVO row : projectCostLedgerController.getCostLedgerPage(request).getData().getList()) {
            assertNull(row.getSourceNo());
            assertNull(row.getSourceDescription());
        }
        verify(costApplyMapper).selectList(any(LambdaQueryWrapperX.class));
        verifyNoMoreInteractions(costApplyMapper);
        verifyNoInteractions(requisitionMapper, reworkMapper, workReportMapper, reconciliationMapper);
    }

    @Test
    void testEmptyPageDoesNotQueryNames() {
        ProjectCostLedgerPageReqVO request = new ProjectCostLedgerPageReqVO();
        when(projectCostLedgerService.getCostLedgerPage(request)).thenReturn(new PageResult<>(Collections.emptyList(), 0L));
        assertTrue(projectCostLedgerController.getCostLedgerPage(request).getData().getList().isEmpty());
        verifyNoInteractions(projectBaseMapper, costApplyMapper, requisitionMapper, reworkMapper,
                workReportMapper, reconciliationMapper);
    }

    @Test
    void testNameQueryFailureIsNotHidden() {
        ProjectCostLedgerPageReqVO request = new ProjectCostLedgerPageReqVO();
        when(projectCostLedgerService.getCostLedgerPage(request)).thenReturn(new PageResult<>(
                Collections.singletonList(source("cost_apply", 20L)), 1L));
        IllegalStateException failure = new IllegalStateException("source query failed");
        when(costApplyMapper.selectList(any(LambdaQueryWrapperX.class))).thenThrow(failure);
        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> projectCostLedgerController.getCostLedgerPage(request)));
    }

    private ProjectCostLedgerDO source(String type, Long id) {
        return ProjectCostLedgerDO.builder().id(100L).sourceType(type).sourceId(id)
                .amount(new BigDecimal("8.50")).build();
    }

    private ProjectCostLedgerDO costLedgerDO() {
        ProjectCostLedgerDO ledger = ProjectCostLedgerDO.builder()
                .id(100L)
                .projectId(10L)
                .sourceType("cost_apply")
                .sourceId(20L)
                .costType("transport")
                .amount(new BigDecimal("128.50"))
                .occurDate(LocalDate.of(2026, 7, 2))
                .remark("repair freight")
                .build();
        ledger.setCreateTime(LocalDateTime.of(2026, 7, 2, 9, 30));
        return ledger;
    }

}
