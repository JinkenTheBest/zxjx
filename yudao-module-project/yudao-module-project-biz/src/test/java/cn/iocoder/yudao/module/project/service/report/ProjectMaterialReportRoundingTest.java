package cn.iocoder.yudao.module.project.service.report;

import cn.iocoder.yudao.module.project.controller.admin.report.vo.*;
import cn.iocoder.yudao.module.project.service.report.presentation.ProjectReportPresentationRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class ProjectMaterialReportRoundingTest {
    private final ProjectReportPresentationRegistry registry=new ProjectReportPresentationRegistry();
    private ProjectReportExportRowRespVO row(String dimension,String amount) {
        Map<String,Object> fields=new LinkedHashMap<>();fields.put("amount",amount);fields.put("quantity","1.2345");
        return new ProjectReportExportRowRespVO().setDimension(dimension).setMetricName("领料金额").setMetricValue(amount).setMetricUnit("元").setAttributes(fields);
    }
    private ProjectReportQueryRespVO response(Map<String,Object> row) {
        return new ProjectReportQueryRespVO().setReportCode("material").setRows(Collections.singletonList(row))
                .setColumns(Collections.singletonList(new ProjectReportQueryRespVO.ColumnRespVO().setFieldCode("amount").setTitle("领料金额")));
    }
    @Test void summarySumsExactProjectAmountsBeforeRoundingAndDoesNotMutateSource() {
        ProjectReportExportRowRespVO first=row("项目","0.005"),second=row("项目","0.005"),material=row("物料","0.010");
        Map<String,Object> projected=new LinkedHashMap<>(first.getAttributes());projected.put("metric_value","0.005");
        ProjectReportQueryRespVO result=response(projected);
        registry.decorate("material",result,Arrays.asList(first,second,material),false);
        assertEquals("0.01",result.getSummaryCards().get(0).getValue());
        assertEquals("0.01",result.getSections().get(0).getRows().get(0).get("amount"));
        assertEquals("0.01",result.getSections().get(1).getRows().get(0).get("amount"));
        assertEquals("0.01",result.getRows().get(0).get("metric_value"));
        assertEquals("1.2345",result.getRows().get(0).get("quantity"));
        assertEquals("0.005",first.getAttributes().get("amount"));assertEquals("0.005",first.getMetricValue());
    }
    @Test void groupedFinalAmountRoundsHalfUpAndExcelUsesSameValue() {
        Map<String,Object> grouped=new LinkedHashMap<>();grouped.put("amount","0.015");grouped.put("metric_value","0.015");
        ProjectReportQueryRespVO result=response(grouped);
        registry.decorate("material",result,Arrays.asList(row("项目","0.005"),row("项目","0.010")),true);
        assertEquals("0.02",result.getSummaryCards().get(0).getValue());assertEquals("0.02",grouped.get("amount"));assertEquals("0.02",grouped.get("metric_value"));
        List<List<Object>> data=ReflectionTestUtils.invokeMethod(new ProjectReportExcelWriter(),"buildData",result,new ProjectReportExportReqVO());
        assertNotNull(data);assertEquals("0.02",data.get(0).get(6));
    }
    @Test void sectionExportRetainsTwoDecimalsAndLargeDecimalPrecision() {
        ProjectReportQueryRespVO result=response(new LinkedHashMap<>());
        registry.decorate("material",result,Collections.singletonList(row("项目","9007199254740993.995")),false);
        assertEquals("9007199254740994.00",result.getSummaryCards().get(0).getValue());
        List<List<Object>> data=ReflectionTestUtils.invokeMethod(new ProjectReportExcelWriter(),"buildData",result,new ProjectReportExportReqVO());
        assertNotNull(data);assertTrue(data.get(0).contains("9007199254740994.00"));
    }
}
