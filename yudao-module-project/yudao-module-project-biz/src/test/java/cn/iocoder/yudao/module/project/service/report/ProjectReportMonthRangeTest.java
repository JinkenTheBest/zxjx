package cn.iocoder.yudao.module.project.service.report;

import cn.iocoder.yudao.module.project.controller.admin.report.vo.*;
import com.fasterxml.jackson.databind.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import cn.iocoder.yudao.module.project.service.dashboard.*;
import cn.iocoder.yudao.module.project.controller.admin.dashboard.vo.*;
import cn.iocoder.yudao.module.project.dal.mysql.cost.ProjectCostLedgerMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.*;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.config.*;
import cn.iocoder.yudao.module.project.dal.dataobject.config.*;
import cn.iocoder.yudao.module.project.dal.dataobject.material.*;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
import cn.iocoder.yudao.module.project.service.report.presentation.ProjectReportPresentationRegistry;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.mock.web.MockHttpServletResponse;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.conditions.AbstractWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import java.time.LocalDate;
import java.util.*;
import java.math.BigDecimal;
import java.sql.*;
import java.util.regex.*;
import java.io.ByteArrayInputStream;

class ProjectReportMonthRangeTest {
    private final ObjectMapper json = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    @Test void queryRetainsMonthBounds() throws Exception {
        ProjectReportQueryReqVO query = json.readValue("{\"reportCode\":\"expense\",\"startMonth\":\"2026-10\",\"endMonth\":\"2026-11\"}", ProjectReportQueryReqVO.class);
        assertEquals("2026-10", json.valueToTree(query).path("startMonth").asText());
        assertEquals("2026-11", json.valueToTree(query).path("endMonth").asText());
    }
    @Test void exportRetainsTheSameMonthBounds() throws Exception {
        ProjectReportExportReqVO query = json.readValue("{\"reportCode\":\"material\",\"startMonth\":\"2026-12\",\"endMonth\":\"2027-01\"}", ProjectReportExportReqVO.class);
        assertEquals("2026-12", json.valueToTree(query.toQueryRequest()).path("startMonth").asText());
        assertEquals("2027-01", json.valueToTree(query.toQueryRequest()).path("endMonth").asText());
    }

    @Test void boundariesIncludeLeapMonthAndCrossYear() {
        ProjectReportMonthRange leap = ProjectReportMonthRange.of("expense", "2024-02", "2024-02");
        assertEquals(LocalDate.of(2024,2,1), leap.getStart());
        assertEquals(LocalDate.of(2024,3,1), leap.getEndExclusive());
        ProjectReportMonthRange year = ProjectReportMonthRange.of("cost-structure", "2026-12", "2027-01");
        assertEquals(LocalDate.of(2027,2,1), year.getEndExclusive());
        assertNull(ProjectReportMonthRange.of("material", null, null).getStart());
    }
    @Test void rejectsIncompleteInvalidReverseAndUnsupportedRanges() {
        for (String[] pair : Arrays.asList(new String[]{"2026-11",null}, new String[]{null,"2026-11"},
                new String[]{"2026-13","2026-14"}, new String[]{"2026-11","2026-10"},
                new String[]{"2026-1","2026-02"}, new String[]{"0000-01","2026-11"})) {
            ServiceException error = assertThrows(ServiceException.class, () -> ProjectReportMonthRange.of("expense",pair[0],pair[1]));
            assertTrue(error.getMessage().startsWith("报表月份筛选："));
        }
        assertThrows(ServiceException.class, () -> ProjectReportMonthRange.of("warning-list","2026-10","2026-11"));
    }
    @ParameterizedTest @ValueSource(strings={"material","expense","cost-structure"})
    void exportSelectsPeriodFactsAndUnfilteredKeepsOldPath(String code) {
        ProjectDashboardService dashboard=mock(ProjectDashboardService.class);
        LocalDate start=LocalDate.of(2026,10,1), end=LocalDate.of(2026,12,1);
        when(dashboard.getMaterial(start,end)).thenReturn(new ProjectDashboardMaterialRespVO());
        when(dashboard.getExpense(start,end)).thenReturn(new ProjectDashboardExpenseRespVO());
        when(dashboard.getCostStructure(start,end)).thenReturn(new ProjectDashboardCostStructureRespVO());
        when(dashboard.getMaterial()).thenReturn(new ProjectDashboardMaterialRespVO());
        when(dashboard.getExpense()).thenReturn(new ProjectDashboardExpenseRespVO());
        when(dashboard.getCostStructure()).thenReturn(new ProjectDashboardCostStructureRespVO());
        ProjectReportExportServiceImpl service=new ProjectReportExportServiceImpl();
        ReflectionTestUtils.setField(service,"projectDashboardService",dashboard);
        service.exportReport(new ProjectReportExportReqVO().setReportCode(code).setStartMonth("2026-10").setEndMonth("2026-11"));
        service.exportReport(new ProjectReportExportReqVO().setReportCode(code));
        if ("material".equals(code)) {verify(dashboard).getMaterial(start,end);verify(dashboard).getMaterial();}
        else if ("expense".equals(code)) {verify(dashboard).getExpense(start,end);verify(dashboard).getExpense();}
        else {verify(dashboard).getCostStructure(start,end);verify(dashboard).getCostStructure();}
    }
    @Test void costSummaryUsesPeriodBeforeAggregationAndPreservesCostRules() {
        ProjectCostLedgerMapper ledgers=mock(ProjectCostLedgerMapper.class);
        ProjectBaseMapper projects=mock(ProjectBaseMapper.class);
        LocalDate start=LocalDate.of(2026,11,1), end=start.plusMonths(1);
        when(ledgers.selectListForDashboardCostPeriod(start,end)).thenReturn(Arrays.asList(
                cost("labor","process_initial_labor","100"), cost("outsourcing_service","outsourcing_reconciliation_reverse","-10"),
                cost("purchase","project_purchase_inbound","999")));
        ProjectDashboardServiceImpl service=new ProjectDashboardServiceImpl();
        ReflectionTestUtils.setField(service,"projectCostLedgerMapper",ledgers);
        ReflectionTestUtils.setField(service,"projectBaseMapper",projects);
        assertEquals(0,service.getExpense(start,end).getTotalAmount().compareTo(new BigDecimal("90")));
        assertEquals(0,service.getCostStructure(start,end).getTotalCostAmount().compareTo(new BigDecimal("90")));
        verify(ledgers,times(2)).selectListForDashboardCostPeriod(start,end);
        verify(ledgers,never()).selectListForDashboardCostStructure();
    }
    private ProjectCostLedgerDO cost(String type,String source,String amount) {
        return ProjectCostLedgerDO.builder().id(1L).projectId(1L).costType(type).sourceType(source).amount(new BigDecimal(amount)).build();
    }
    @Test void materialSummaryPreservesAuthorizedCompanyAndProjectHeadersBeforeDateFiltering() {
        ProjectMaterialRequisitionMapper headers=mock(ProjectMaterialRequisitionMapper.class);
        ProjectMaterialRequisitionItemMapper items=mock(ProjectMaterialRequisitionItemMapper.class);
        ProjectMaterialRequisitionOutboundQueryMapper facts=mock(ProjectMaterialRequisitionOutboundQueryMapper.class);
        ProjectDashboardServiceImpl service=new ProjectDashboardServiceImpl();
        ReflectionTestUtils.setField(service,"projectMaterialRequisitionMapper",headers);
        ReflectionTestUtils.setField(service,"projectMaterialRequisitionItemMapper",items);
        ReflectionTestUtils.setField(service,"projectBaseMapper",mock(ProjectBaseMapper.class));
        ReflectionTestUtils.setField(service,"projectMaterialMapper",mock(ProjectMaterialMapper.class));
        ReflectionTestUtils.setField(service,"materialOutboundQueryMapper",facts);
        LocalDate start=LocalDate.of(2026,11,1),end=start.plusMonths(1);
        // 原权限已筛出的公司、项目领料；事实查询返回额外ID也不能扩大范围。
        when(headers.selectListForDashboardMaterial("confirmed")).thenReturn(Arrays.asList(
                ProjectMaterialRequisitionDO.builder().id(8L).projectId(null).build(),
                ProjectMaterialRequisitionDO.builder().id(9L).projectId(1L).build()));
        when(facts.selectAuthorizedIdsInOutboundPeriod(166L,Arrays.asList(8L,9L),start.atStartOfDay(),end.atStartOfDay()))
                .thenReturn(Arrays.asList(8L,9L,999L));
        cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.setTenantId(166L);
        try {
            assertEquals(2L, service.getMaterial(start,end).getRequisitionCount());
            verify(items).selectListByRequisitionIds(Arrays.asList(8L,9L));
            verify(facts).selectAuthorizedIdsInOutboundPeriod(166L,Arrays.asList(8L,9L),start.atStartOfDay(),end.atStartOfDay());
        } finally { cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.clear(); }
    }
    @Test void queryPassesPeriodToFactsAndExcelIncludesChineseTypeAndMonthCriteria() throws Exception {
        ProjectReportExportService export=mock(ProjectReportExportService.class);
        ProjectListViewDefMapper views=mock(ProjectListViewDefMapper.class);
        ProjectListColumnDefMapper columns=mock(ProjectListColumnDefMapper.class);
        ProjectListViewDefDO definition=new ProjectListViewDefDO();definition.setId(1L);definition.setScene("report");definition.setViewCode("expense");definition.setViewName("费用分析");
        when(views.selectByViewCode("expense")).thenReturn(definition);
        ProjectListColumnDefDO column=new ProjectListColumnDefDO();column.setFieldCode("metric_value");column.setTitle("费用金额");column.setVisible(true);
        when(columns.selectListByViewId(1L)).thenReturn(Collections.singletonList(column));
        Map<String,Object> attributes=new HashMap<>();attributes.put("cost_type","labor");attributes.put("amount",new BigDecimal("100"));attributes.put("apply_count",0L);
        when(export.exportReport(any())).thenReturn(new ProjectReportExportResult("test.xls","数据",Collections.singletonList(
                new ProjectReportExportRowRespVO().setDimension("费用类型").setItemName("labor").setMetricValue("100").setAttributes(attributes))));
        ProjectReportQueryServiceImpl service=new ProjectReportQueryServiceImpl();
        ReflectionTestUtils.setField(service,"projectListViewDefMapper",views);ReflectionTestUtils.setField(service,"projectListColumnDefMapper",columns);
        ReflectionTestUtils.setField(service,"projectReportExportService",export);ReflectionTestUtils.setField(service,"projectReportPresentationRegistry",new ProjectReportPresentationRegistry());
        ProjectReportExportReqVO request=new ProjectReportExportReqVO().setReportCode("expense").setStartMonth("2026-10").setEndMonth("2026-11");
        ProjectReportQueryRespVO result=service.queryReport(request.toQueryRequest());
        verify(export).exportReport(argThat(r -> "2026-10".equals(r.getStartMonth()) && "2026-11".equals(r.getEndMonth())));
        MockHttpServletResponse response=new MockHttpServletResponse();new ProjectReportExcelWriter().write(response,result,request);
        try (org.apache.poi.ss.usermodel.Workbook book=WorkbookFactory.create(new ByteArrayInputStream(response.getContentAsByteArray()))) {
            assertNotNull(book.getSheetAt(0).getRow(1));
            List<String> values=new ArrayList<>();book.getSheetAt(0).getRow(1).forEach(c -> values.add(c.toString()));
            assertTrue(values.contains("人工"),values.toString());
            assertTrue(values.stream().anyMatch(v -> v.contains("2026-10至2026-11")),values.toString());
        }
    }
    @Test void materialSqlUsesFinalOutboundTimeAndRestrictsTenantAndAuthorizedIds() throws Exception {
        Class.forName("org.h2.Driver");
        java.lang.reflect.Method method=ProjectMaterialRequisitionOutboundQueryMapper.class.getMethod(
                "selectAuthorizedIdsInOutboundPeriod",Long.class,List.class,java.time.LocalDateTime.class,java.time.LocalDateTime.class);
        assertEquals("true",method.getAnnotation(com.baomidou.mybatisplus.annotation.InterceptorIgnore.class).dataPermission());
        String script=method.getAnnotation(org.apache.ibatis.annotations.Select.class).value()[0];
        Map<String,Object> params=new HashMap<>(); params.put("tenant",166L);params.put("ids",Arrays.asList(1L,2L,3L,4L,5L,6L,8L));
        params.put("start",LocalDate.of(2024,2,1).atStartOfDay());params.put("endExclusive",LocalDate.of(2024,3,1).atStartOfDay());
        org.apache.ibatis.mapping.BoundSql bound=new org.apache.ibatis.scripting.xmltags.XMLLanguageDriver()
                .createSqlSource(new org.apache.ibatis.session.Configuration(),script,Map.class).getBoundSql(params);
        try(Connection db=DriverManager.getConnection("jdbc:h2:mem:ph2086_material;MODE=MySQL;DB_CLOSE_DELAY=-1","sa","")) {
            db.createStatement().execute("CREATE TABLE project_stock_ledger(biz_id BIGINT,tenant_id BIGINT,biz_type VARCHAR,direction VARCHAR,reverse_flag INT,create_time TIMESTAMP)");
            db.createStatement().execute("INSERT INTO project_stock_ledger VALUES"
                +"(1,166,'material_requisition','out',0,'2024-02-01 00:00:00'),(1,166,'material_requisition','out',0,'2024-02-29 23:59:59'),"
                +"(2,166,'material_requisition','out',0,'2024-03-01 00:00:00'),(3,166,'material_requisition','out',0,'2024-01-31 23:59:59'),"
                +"(4,999,'material_requisition','out',0,'2024-02-15'),(5,166,'material_requisition','in',0,'2024-02-15'),"
                +"(6,166,'material_requisition','out',1,'2024-02-15'),(7,166,'material_requisition','out',0,'2024-02-15'),"
                +"(8,166,'material_requisition','out',0,'2024-02-29 23:59:59'),(8,166,'material_requisition','out',0,'2024-03-01 00:00:00')");
            try(PreparedStatement statement=db.prepareStatement(bound.getSql())) {
                for(int i=0;i<bound.getParameterMappings().size();i++) {
                    String key=bound.getParameterMappings().get(i).getProperty();
                    statement.setObject(i+1,bound.hasAdditionalParameter(key)?bound.getAdditionalParameter(key):params.get(key));
                }
                ResultSet rows=statement.executeQuery();List<Long> ids=new ArrayList<>();while(rows.next())ids.add(rows.getLong(1));
                assertEquals(Collections.singletonList(1L),ids);
            }
        }
    }
    @ParameterizedTest @ValueSource(strings={"expense","cost-structure"})
    void groupedExcelUsesBusinessLabelsWithoutDimension(String code) throws Exception {
        Map<String,Object> row=new HashMap<>(); row.put("item_name","labor");
        if ("cost-structure".equals(code)) row.put("itemDimensions",Collections.singletonList("成本类型"));
        ProjectReportQueryRespVO result=new ProjectReportQueryRespVO().setReportCode(code).setReportName("成本报表")
                .setRows(Collections.singletonList(row)).setColumns(Collections.singletonList(
                        new ProjectReportQueryRespVO.ColumnRespVO().setFieldCode("item_name").setTitle("业务项目")));
        MockHttpServletResponse response=new MockHttpServletResponse();
        new ProjectReportExcelWriter().write(response,result,new ProjectReportExportReqVO().setReportCode(code));
        try(org.apache.poi.ss.usermodel.Workbook book=WorkbookFactory.create(new ByteArrayInputStream(response.getContentAsByteArray()))) {
            assertEquals("人工",book.getSheetAt(0).getRow(1).getCell(6).getStringCellValue());
        }
    }
    @Test void costSqlIncludesLastDayAndExcludesFollowingMonth() throws Exception {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(),""),ProjectCostLedgerDO.class);
        ProjectCostLedgerMapper mapper=mock(ProjectCostLedgerMapper.class,CALLS_REAL_METHODS);
        Class.forName("org.h2.Driver");
        try(Connection db=DriverManager.getConnection("jdbc:h2:mem:ph2086_cost;MODE=MySQL;DB_CLOSE_DELAY=-1","sa","")) {
            db.createStatement().execute("CREATE TABLE project_cost_ledger(id BIGINT,occur_date DATE)");
            db.createStatement().execute("INSERT INTO project_cost_ledger VALUES(1,'2024-02-01'),(2,'2024-02-29'),(3,'2024-03-01'),(4,'2024-01-31'),(5,NULL)");
            doAnswer(call -> { assertEquals(Arrays.asList(1L,2L),executeIds(db,"project_cost_ledger",call.getArgument(0)));return Collections.emptyList(); }).when(mapper).selectList(any(Wrapper.class));
            mapper.selectListForDashboardCostPeriod(LocalDate.of(2024,2,1),LocalDate.of(2024,3,1));
            verify(mapper).selectList(any(Wrapper.class));
        }
    }
    private List<Long> executeIds(Connection db,String table,AbstractWrapper<?,?,?> wrapper) throws Exception {
        String segment=wrapper.getSqlSegment();
        Matcher matcher=Pattern.compile("#\\{ew\\.paramNameValuePairs\\.([^}]+)}").matcher(segment);
        List<Object> values=new ArrayList<>();StringBuffer sql=new StringBuffer();
        while(matcher.find()){values.add(wrapper.getParamNameValuePairs().get(matcher.group(1)));matcher.appendReplacement(sql,"?");}matcher.appendTail(sql);
        try(PreparedStatement statement=db.prepareStatement("SELECT id FROM "+table+" WHERE "+sql)) {
            for(int i=0;i<values.size();i++) statement.setObject(i+1,values.get(i));
            ResultSet rows=statement.executeQuery();List<Long> ids=new ArrayList<>();while(rows.next()) ids.add(rows.getLong(1));return ids;
        }
    }
}
