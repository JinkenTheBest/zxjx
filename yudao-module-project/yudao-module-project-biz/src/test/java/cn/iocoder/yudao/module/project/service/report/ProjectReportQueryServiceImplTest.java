package cn.iocoder.yudao.module.project.service.report;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectReportExportReqVO;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectReportExportRowRespVO;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectReportQueryReqVO;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectReportQueryRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectListColumnDefDO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectListViewDefDO;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectListColumnDefMapper;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectListViewDefMapper;
import cn.iocoder.yudao.module.project.service.report.presentation.ProjectReportPresentationRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.math.BigDecimal;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.REPORT_QUERY_CONDITION_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.REPORT_QUERY_DEF_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.REPORT_QUERY_FIELD_UNSUPPORTED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProjectReportQueryServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private ProjectReportQueryServiceImpl projectReportQueryService;

    @Mock
    private ProjectListViewDefMapper projectListViewDefMapper;
    @Mock
    private ProjectListColumnDefMapper projectListColumnDefMapper;
    @Mock
    private ProjectReportExportService projectReportExportService;
    @Mock
    private ProjectReportPresentationRegistry projectReportPresentationRegistry;

    @ParameterizedTest
    @CsvSource({"contains,轴,轴承,true", "eq,轴承,轴承,true", "ne,轴承,螺母,true",
            "eq,轴承,螺母,false", "ne,轴承,轴承,false"})
    void materialFiltersApplyToProjectAndMaterialTogether(String operator, String value,
                                                            String materialName, boolean expected) {
        when(projectListViewDefMapper.selectByViewCode("material")).thenReturn(reportDef("material"));
        when(projectListColumnDefMapper.selectListByViewId(10L)).thenReturn(Collections.singletonList(
                column("project_name", "项目名称", true, true, false, 10)));
        when(projectReportExportService.exportMaterialReport(org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any())).thenAnswer(invocation -> {
            java.util.function.BiPredicate<cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO,
                    cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO> predicate =
                    invocation.getArgument(1);
            cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO project =
                    cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO.builder()
                            .projectName("维修项目").projectCode("P1").build();
            cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO material =
                    cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO.builder()
                            .materialName(materialName).materialCode("M1").build();
            assertEquals(expected, predicate.test(project, material));
            assertFalse(predicate.test(cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO.builder()
                    .projectName("其他项目").build(), material));
            assertFalse(predicate.test(null, material));
            assertFalse(predicate.test(project, null));
            return new ProjectReportExportResult("material.xls", "数据", Arrays.asList(
                    new ProjectReportExportRowRespVO().setProjectName("维修项目")
                            .setAttributes(Collections.singletonMap("amount", "80")),
                    new ProjectReportExportRowRespVO().setProjectName("维修项目")
                            .setAttributes(Collections.singletonMap("amount", "20"))));
        });
        ProjectReportQueryReqVO request = new ProjectReportQueryReqVO().setReportCode("material")
                .setFilters(Arrays.asList(
                        new ProjectReportQueryReqVO.FilterReqVO().setFieldCode("project_name")
                                .setOperator("contains").setValue("维修"),
                        new ProjectReportQueryReqVO.FilterReqVO().setFieldCode("material_name")
                                .setOperator(operator).setValue(value),
                        new ProjectReportQueryReqVO.FilterReqVO().setFieldCode("amount")
                                .setOperator("gt").setValue("50")));
        assertEquals(1L, projectReportQueryService.queryReport(request).getTotal());
        verify(projectReportExportService).exportMaterialReport(org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"receipt-trend", " RECEIPT_TREND ", "customer-trend", "CUSTOMER_TREND"})
    void closedReceiptDefinitionsAreRejectedBeforeReadingDefinitionsOrRows(String code) {
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> projectReportQueryService.queryReport(new ProjectReportQueryReqVO().setReportCode(code)));
        verifyNoInteractions(projectListViewDefMapper, projectListColumnDefMapper, projectReportExportService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"filter", "sort", "group"})
    void retiredReceiptFieldCannotBeUsedAsAQueryCondition(String condition) {
        when(projectListViewDefMapper.selectByViewCode("profit-rank")).thenReturn(reportDef("profit-rank"));
        when(projectListColumnDefMapper.selectListByViewId(10L)).thenReturn(Collections.singletonList(
                column("project_name", "项目名称", true, true, false, 10)));
        ProjectReportQueryReqVO request = new ProjectReportQueryReqVO().setReportCode("profit-rank");
        switch (condition) {
            case "filter":
                request.setFilters(Collections.singletonList(new ProjectReportQueryReqVO.FilterReqVO()
                        .setFieldCode("receivedAmount").setOperator("eq").setValue("1")));
                break;
            case "sort":
                request.setSorts(Collections.singletonList(new ProjectReportQueryReqVO.SortReqVO()
                        .setFieldCode("received_amount").setOrder("desc")));
                break;
            default:
                request.setGroupBy(Collections.singletonList("received_amount"));
        }
        assertServiceException(() -> projectReportQueryService.queryReport(request), REPORT_QUERY_FIELD_UNSUPPORTED);
        verifyNoInteractions(projectReportExportService);
    }

    @Test
    void profitReportOmitsConfiguredAndReturnedReceiptFieldsAndKeepsNullRate() {
        when(projectListViewDefMapper.selectByViewCode("profit-rank")).thenReturn(reportDef("profit-rank"));
        when(projectListColumnDefMapper.selectListByViewId(10L)).thenReturn(Arrays.asList(
                column("project_name", "项目名称", true, true, false, 10),
                column("receivedAmount", "已回款", true, true, false, 20),
                column("profit_rate", "回款利润率", true, true, false, 30)));
        Map<String, Object> attributes = new LinkedHashMap<>();
        attributes.put("profit_rate", null);
        attributes.put("profit_amount", new BigDecimal("-80.00"));
        attributes.put("contract_amount", BigDecimal.ZERO);
        attributes.put("total_cost_amount", new BigDecimal("80.00"));
        attributes.put("received_amount", new BigDecimal("600.00"));
        when(projectReportExportService.exportReport(eq(new ProjectReportExportReqVO().setReportCode("profit-rank"))))
                .thenReturn(new ProjectReportExportResult("test.xls", "数据", Collections.singletonList(
                        new ProjectReportExportRowRespVO().setDimension("项目").setProjectName("零金额项目").setAttributes(attributes))));
        org.springframework.test.util.ReflectionTestUtils.setField(projectReportQueryService,
                "projectReportPresentationRegistry", new ProjectReportPresentationRegistry());

        ProjectReportQueryRespVO response = projectReportQueryService.queryReport(new ProjectReportQueryReqVO().setReportCode("profit-rank"));

        assertEquals("毛利率", response.getColumns().get(1).getTitle());
        assertFalse(response.getRows().get(0).containsKey("received_amount"));
        assertTrue(response.getRows().get(0).containsKey("profit_rate"));
        assertNull(response.getRows().get(0).get("profit_rate"));
        assertEquals("项目利润", response.getSummaryCards().get(2).getTitle());
        assertFalse(response.getSections().get(0).getRows().get(0).containsKey("received_amount"));
    }

    @ParameterizedTest
    @CsvSource({"lt,0,实际亏损", "eq,0.5,毛利五成", "ne,0.5,实际亏损", "eq,,金额为零"})
    void filtersProfitRatesWithoutComparingUndefinedRatesToNumbers(String operator, String value, String expected) {
        when(projectListViewDefMapper.selectByViewCode("profit-rank")).thenReturn(reportDef("profit-rank"));
        when(projectListColumnDefMapper.selectListByViewId(10L)).thenReturn(Collections.singletonList(
                column("project_name", "项目名称", true, true, false, 10)));
        when(projectReportExportService.exportReport(eq(new ProjectReportExportReqVO().setReportCode("profit-rank"))))
                .thenReturn(new ProjectReportExportResult("test.xls", "数据", Arrays.asList(
                        profitRow("金额为零", null), profitRow("实际亏损", new BigDecimal("-0.25")),
                        profitRow("毛利五成", new BigDecimal("0.50")))));
        ProjectReportQueryReqVO request = new ProjectReportQueryReqVO().setReportCode("profit-rank")
                .setFilters(Collections.singletonList(new ProjectReportQueryReqVO.FilterReqVO()
                        .setFieldCode("profit_rate").setOperator(operator).setValue(value)));

        ProjectReportQueryRespVO result = projectReportQueryService.queryReport(request);

        assertEquals(Collections.singletonList(expected), result.getRows().stream()
                .map(row -> row.get("project_name")).collect(Collectors.toList()));
    }

    private ProjectReportExportRowRespVO profitRow(String name, BigDecimal rate) {
        return new ProjectReportExportRowRespVO().setDimension("项目").setProjectName(name)
                .setAttributes(Collections.singletonMap("profit_rate", rate));
    }

    @ParameterizedTest
    @CsvSource({"eq,freight", "ne,labor"})
    void expenseSummaryUsesTheFilteredCostTypeWithoutCountingBothViews(String operator, String value) {
        when(projectListViewDefMapper.selectByViewCode("expense")).thenReturn(reportDef("expense"));
        when(projectListColumnDefMapper.selectListByViewId(10L)).thenReturn(Arrays.asList(
                column("cost_type", "费用类型", true, true, false, 10),
                column("amount", "费用金额", true, true, true, 20)));
        when(projectReportExportService.exportReport(eq(new ProjectReportExportReqVO().setReportCode("expense"))))
                .thenReturn(new ProjectReportExportResult("test.xls", "数据", Arrays.asList(
                        new ProjectReportExportRowRespVO().setDimension("项目")
                                .setAttributes(reportFields("amount", new BigDecimal("143.80"), "apply_count", 3)),
                        new ProjectReportExportRowRespVO().setDimension("费用类型")
                                .setAttributes(reportFields("cost_type", "freight", "amount", new BigDecimal("42.80"), "apply_count", 1)),
                        new ProjectReportExportRowRespVO().setDimension("费用类型")
                                .setAttributes(reportFields("cost_type", "labor", "amount", new BigDecimal("101.00"), "apply_count", 2)))));
        org.springframework.test.util.ReflectionTestUtils.setField(projectReportQueryService,
                "projectReportPresentationRegistry", new ProjectReportPresentationRegistry());

        ProjectReportQueryReqVO request = new ProjectReportQueryReqVO().setReportCode("expense");
        ProjectReportQueryRespVO unfiltered = projectReportQueryService.queryReport(request);
        assertEquals("143.80", unfiltered.getSummaryCards().get(0).getValue());
        assertEquals("涉及项目", unfiltered.getSummaryCards().get(2).getTitle());
        assertEquals(1L, unfiltered.getSummaryCards().get(2).getValue());

        ProjectReportQueryRespVO filtered = projectReportQueryService.queryReport(request.setFilters(Collections.singletonList(
                new ProjectReportQueryReqVO.FilterReqVO().setFieldCode("cost_type").setOperator(operator).setValue(value))));
        assertEquals(1L, filtered.getTotal());
        assertEquals("42.80", filtered.getSections().get(0).getRows().get(0).get("amount"));
        assertEquals("42.80", filtered.getSummaryCards().get(0).getValue());
        assertEquals("1", filtered.getSummaryCards().get(1).getValue());
        assertEquals(2, filtered.getSummaryCards().size());
    }

    @ParameterizedTest
    @CsvSource({"project_name,选中项目", "projectCode,PJ-001"})
    void projectFilterRebuildsStatusAndProgressDistributions(String field, String value) {
        when(projectListViewDefMapper.selectByViewCode("project-progress")).thenReturn(reportDef("project-progress"));
        when(projectListColumnDefMapper.selectListByViewId(10L)).thenReturn(Arrays.asList(
                column("project_name", "项目名称", true, true, false, 10),
                column("project_code", "项目编号", true, true, false, 20),
                column("status", "项目状态", true, true, false, 30)));
        when(projectReportExportService.exportReport(eq(new ProjectReportExportReqVO().setReportCode("project-progress"))))
                .thenReturn(new ProjectReportExportResult("test.xls", "数据", Arrays.asList(
                        new ProjectReportExportRowRespVO().setDimension("进度区间").setItemName("100")
                                .setAttributes(reportFields("project_count", 2L)),
                        new ProjectReportExportRowRespVO().setDimension("项目状态").setItemName("已完成")
                                .setAttributes(reportFields("status", "已完成", "project_count", 2L)),
                        new ProjectReportExportRowRespVO().setDimension("项目").setProjectCode("PJ-001").setProjectName("选中项目")
                                .setAttributes(reportFields("status", "已完成", "progress_percent", new BigDecimal("100"))),
                        new ProjectReportExportRowRespVO().setDimension("项目").setProjectCode("PJ-002").setProjectName("其他项目")
                                .setAttributes(reportFields("status", "已完成", "progress_percent", new BigDecimal("100"))))));
        org.springframework.test.util.ReflectionTestUtils.setField(projectReportQueryService,
                "projectReportPresentationRegistry", new ProjectReportPresentationRegistry());

        ProjectReportQueryReqVO request = new ProjectReportQueryReqVO().setReportCode("project-progress")
                .setFilters(Collections.singletonList(new ProjectReportQueryReqVO.FilterReqVO()
                        .setFieldCode(field).setOperator("eq").setValue(value)));
        ProjectReportQueryRespVO filtered = projectReportQueryService.queryReport(request);

        assertEquals(1L, filtered.getTotal());
        assertEquals(1L, filtered.getSummaryCards().get(2).getValue());
        assertEquals("已完成", filtered.getSections().get(1).getRows().get(0).get("status"));
        assertEquals(1L, filtered.getSections().get(1).getRows().get(0).get("project_count"));
        Map<Object, Object> progressCounts = filtered.getSections().get(2).getRows().stream()
                .collect(Collectors.toMap(row -> row.get("item_name"), row -> row.get("project_count")));
        assertEquals(reportFields("0-25", 0L, "25-50", 0L, "50-75", 0L, "75-100", 0L, "100", 1L), progressCounts);
    }

    private Map<String, Object> reportFields(Object... fields) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (int i = 0; i < fields.length; i += 2) {
            result.put((String) fields[i], fields[i + 1]);
        }
        return result;
    }

    @Test
    void testQueryReport_projectsConfiguredVisibleColumns() {
        ProjectListViewDefDO reportDef = reportDef("project-rank");
        when(projectListViewDefMapper.selectByViewCode(eq("project-rank"))).thenReturn(reportDef);
        when(projectListColumnDefMapper.selectListByViewId(eq(10L))).thenReturn(Arrays.asList(
                column("project_code", "Project Code", true, true, false, 10),
                column("metric_value", "Progress", true, false, true, 20),
                column("remark", "Remark", false, false, false, 30)));
        when(projectReportExportService.exportReport(eq(new ProjectReportExportReqVO().setReportCode("project-rank"))))
                .thenReturn(new ProjectReportExportResult("rank.xls", "data", Collections.singletonList(
                        new ProjectReportExportRowRespVO()
                                .setProjectCode("PJ-001")
                                .setProjectName("Pump Station")
                                .setMetricValue("88.5000")
                                .setRemark("hidden"))));

        ProjectReportQueryRespVO result = projectReportQueryService.queryReport(
                new ProjectReportQueryReqVO().setReportCode("project-rank"));

        assertEquals("project-rank", result.getReportCode());
        assertEquals("Project Rank", result.getReportName());
        assertEquals(2, result.getColumns().size());
        assertEquals("project_code", result.getColumns().get(0).getFieldCode());
        assertEquals("Project Code", result.getColumns().get(0).getTitle());
        assertEquals(Boolean.TRUE, result.getColumns().get(0).getSortable());
        assertEquals(Boolean.TRUE, result.getColumns().get(1).getSummary());
        assertEquals(1L, result.getTotal());
        assertEquals("PJ-001", result.getRows().get(0).get("project_code"));
        assertEquals("88.5000", result.getRows().get(0).get("metric_value"));
        assertFalse(result.getRows().get(0).containsKey("remark"));

        verify(projectListViewDefMapper).selectByViewCode(eq("project-rank"));
        verify(projectListColumnDefMapper).selectListByViewId(eq(10L));
        verify(projectReportExportService).exportReport(eq(new ProjectReportExportReqVO().setReportCode("project-rank")));
    }

    @Test
    void testQueryReport_appliesFilterAndSort() {
        ProjectListViewDefDO reportDef = reportDef("warning-list");
        when(projectListViewDefMapper.selectByViewCode(eq("warning-list"))).thenReturn(reportDef);
        when(projectListColumnDefMapper.selectListByViewId(eq(10L))).thenReturn(Arrays.asList(
                column("item_name", "Material", true, true, false, 10),
                column("metric_value", "Gap", true, true, true, 20)));
        when(projectReportExportService.exportReport(eq(new ProjectReportExportReqVO().setReportCode("warning-list"))))
                .thenReturn(new ProjectReportExportResult("warning.xls", "data", Arrays.asList(
                        new ProjectReportExportRowRespVO().setItemName("Bearing A").setMetricValue("5.0000"),
                        new ProjectReportExportRowRespVO().setItemName("Seal").setMetricValue("99.0000"),
                        new ProjectReportExportRowRespVO().setItemName("Bearing B").setMetricValue("10.0000"))));

        ProjectReportQueryReqVO reqVO = new ProjectReportQueryReqVO()
                .setReportCode("warning-list")
                .setFilters(Collections.singletonList(new ProjectReportQueryReqVO.FilterReqVO()
                        .setFieldCode("item_name")
                        .setOperator("contains")
                        .setValue("Bearing")))
                .setSorts(Collections.singletonList(new ProjectReportQueryReqVO.SortReqVO()
                        .setFieldCode("metric_value")
                        .setOrder("desc")));

        ProjectReportQueryRespVO result = projectReportQueryService.queryReport(reqVO);

        assertEquals(2L, result.getTotal());
        assertEquals("Bearing B", result.getRows().get(0).get("item_name"));
        assertEquals("10.0000", result.getRows().get(0).get("metric_value"));
        assertEquals("Bearing A", result.getRows().get(1).get("item_name"));
    }

    @Test
    void testQueryReport_nonReportDefinitionFailsLoudly() {
        ProjectListViewDefDO nonReportDef = reportDef("project-list");
        nonReportDef.setScene("list");
        when(projectListViewDefMapper.selectByViewCode(eq("project-list"))).thenReturn(nonReportDef);

        assertServiceException(() -> projectReportQueryService.queryReport(
                new ProjectReportQueryReqVO().setReportCode("project-list")), REPORT_QUERY_DEF_NOT_EXISTS);
    }

    @Test
    void testQueryReport_groupsByConfiguredFieldAndSumsSummaryColumns() {
        when(projectListViewDefMapper.selectByViewCode(eq("project-rank"))).thenReturn(reportDef("project-rank"));
        when(projectListColumnDefMapper.selectListByViewId(eq(10L))).thenReturn(Arrays.asList(
                column("dimension", "Dimension", true, false, false, 10),
                column("metric_value", "Amount", true, false, true, 20),
                column("remark", "Remark", true, false, false, 30)));
        when(projectReportExportService.exportReport(eq(new ProjectReportExportReqVO().setReportCode("project-rank"))))
                .thenReturn(new ProjectReportExportResult("rank.xls", "data", Arrays.asList(
                        new ProjectReportExportRowRespVO()
                                .setDimension("production")
                                .setMetricValue("5.0000")
                                .setRemark("first"),
                        new ProjectReportExportRowRespVO()
                                .setDimension("production")
                                .setMetricValue("10.5000")
                                .setRemark("second"),
                        new ProjectReportExportRowRespVO()
                                .setDimension("purchase")
                                .setMetricValue("2.0000")
                                .setRemark("third"))));

        ProjectReportQueryRespVO result = projectReportQueryService.queryReport(new ProjectReportQueryReqVO()
                .setReportCode("project-rank")
                .setGroupBy(Collections.singletonList("dimension")));

        assertEquals(2L, result.getTotal());
        assertEquals(2, result.getColumns().size());
        assertEquals("dimension", result.getColumns().get(0).getFieldCode());
        assertEquals("metric_value", result.getColumns().get(1).getFieldCode());
        assertEquals("production", result.getRows().get(0).get("dimension"));
        assertEquals("15.5000", result.getRows().get(0).get("metric_value"));
        assertFalse(result.getRows().get(0).containsKey("remark"));
        assertEquals("purchase", result.getRows().get(1).get("dimension"));
        assertEquals("2.0000", result.getRows().get(1).get("metric_value"));
    }

    @Test
    void testQueryReport_groupByWithoutSummaryColumnFailsLoudly() {
        when(projectListViewDefMapper.selectByViewCode(eq("project-rank"))).thenReturn(reportDef("project-rank"));
        when(projectListColumnDefMapper.selectListByViewId(eq(10L))).thenReturn(Collections.singletonList(
                column("dimension", "Dimension", true, false, false, 10)));

        assertServiceException(() -> projectReportQueryService.queryReport(new ProjectReportQueryReqVO()
                        .setReportCode("project-rank")
                        .setGroupBy(Collections.singletonList("dimension"))),
                REPORT_QUERY_CONDITION_INVALID);
    }

    @Test
    void testQueryReport_groupByNonNumericSummaryFieldFailsLoudly() {
        when(projectListViewDefMapper.selectByViewCode(eq("project-rank"))).thenReturn(reportDef("project-rank"));
        when(projectListColumnDefMapper.selectListByViewId(eq(10L))).thenReturn(Arrays.asList(
                column("dimension", "Dimension", true, false, false, 10),
                column("project_code", "Project Code", true, false, true, 20)));

        assertServiceException(() -> projectReportQueryService.queryReport(new ProjectReportQueryReqVO()
                        .setReportCode("project-rank")
                        .setGroupBy(Collections.singletonList("dimension"))),
                REPORT_QUERY_CONDITION_INVALID);
    }

    @Test
    void testQueryReport_unsupportedGroupByFailsLoudly() {
        when(projectListViewDefMapper.selectByViewCode(eq("project-rank"))).thenReturn(reportDef("project-rank"));
        when(projectListColumnDefMapper.selectListByViewId(eq(10L))).thenReturn(Collections.singletonList(
                column("metric_value", "Amount", true, false, true, 20)));

        assertServiceException(() -> projectReportQueryService.queryReport(new ProjectReportQueryReqVO()
                        .setReportCode("project-rank")
                        .setGroupBy(Collections.singletonList("dept_id"))),
                REPORT_QUERY_FIELD_UNSUPPORTED);
    }

    @Test
    void testCostStructure_preservesDimensionsWithoutChangingGroupedValuesOrFilters() {
        when(projectListViewDefMapper.selectByViewCode(eq("cost-structure"))).thenReturn(reportDef("cost-structure"));
        when(projectListColumnDefMapper.selectListByViewId(eq(10L))).thenReturn(Arrays.asList(
                column("item_name", "项目", true, false, false, 10),
                column("metric_value", "金额", true, false, true, 20)));
        when(projectReportExportService.exportReport(eq(new ProjectReportExportReqVO().setReportCode("cost-structure"))))
                .thenReturn(new ProjectReportExportResult("cost.xls", "data", Arrays.asList(
                        new ProjectReportExportRowRespVO().setDimension("成本类型").setItemName("work_report").setMetricValue("3"),
                        new ProjectReportExportRowRespVO().setDimension("来源类型").setItemName("work_report").setMetricValue("7"))));

        ProjectReportQueryReqVO request = new ProjectReportQueryReqVO().setReportCode("cost-structure")
                .setGroupBy(Collections.singletonList("item_name"));
        ProjectReportQueryRespVO grouped = projectReportQueryService.queryReport(request);
        assertEquals(1L, grouped.getTotal());
        assertEquals("10", grouped.getRows().get(0).get("metric_value"));
        assertEquals("work_report", grouped.getRows().get(0).get("item_name"));
        assertEquals(Arrays.asList("成本类型", "来源类型"), grouped.getRows().get(0).get("itemDimensions"));
        assertEquals(2, grouped.getColumns().size());

        request.setFilters(Collections.singletonList(new ProjectReportQueryReqVO.FilterReqVO()
                .setFieldCode("dimension").setOperator("eq").setValue("成本类型")));
        ProjectReportQueryRespVO filtered = projectReportQueryService.queryReport(request);
        assertEquals("3", filtered.getRows().get(0).get("metric_value"));
        assertEquals(Collections.singletonList("成本类型"), filtered.getRows().get(0).get("itemDimensions"));

        request.setGroupBy(Collections.emptyList());
        assertEquals(Collections.singletonList("成本类型"),
                projectReportQueryService.queryReport(request).getRows().get(0).get("itemDimensions"));
    }

    private ProjectListViewDefDO reportDef(String viewCode) {
        return ProjectListViewDefDO.builder()
                .id(10L)
                .viewCode(viewCode)
                .viewName("Project Rank")
                .scene("report")
                .build();
    }

    private ProjectListColumnDefDO column(String fieldCode, String title, boolean visible, boolean sortable,
                                          boolean summary, int sortNo) {
        return ProjectListColumnDefDO.builder()
                .fieldCode(fieldCode)
                .title(title)
                .visible(visible)
                .sortable(sortable)
                .summary(summary)
                .sortNo(sortNo)
                .build();
    }

}
