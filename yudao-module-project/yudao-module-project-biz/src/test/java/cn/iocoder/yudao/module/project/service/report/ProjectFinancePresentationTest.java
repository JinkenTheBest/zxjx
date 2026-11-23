package cn.iocoder.yudao.module.project.service.report;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.project.controller.admin.companycost.vo.*;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.*;
import cn.iocoder.yudao.module.project.dal.mysql.companycost.ProjectCompanyCostMapper;
import cn.iocoder.yudao.module.project.service.companycost.ProjectCompanyCostServiceImpl;
import cn.iocoder.yudao.module.project.service.report.presentation.ProjectReportPresentationRegistry;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ProjectFinancePresentationTest {
    private final ProjectCompanyCostMapper mapper=mock(ProjectCompanyCostMapper.class, CALLS_REAL_METHODS);
    private final ProjectCompanyCostServiceImpl service=new ProjectCompanyCostServiceImpl();
    ProjectFinancePresentationTest(){ReflectionTestUtils.setField(service,"mapper",mapper);}
    private Map<String,Object> category(String name,String amount,long count) {
        Map<String,Object> value=new HashMap<>();value.put("costType",name);value.put("totalAmount",new BigDecimal(amount));value.put("totalCount",count);return value;
    }
    @Test void companySummaryKeepsExpenseTypesAndExactTotalFromSameRead() {
        doReturn(Arrays.asList(category("办公室租金","9007199254740993.99",2),category("material","0.01",1))).when(mapper).selectMaps(any());
        ProjectCompanyCostSummaryRespVO result=service.summary(new ProjectCompanyCostPageReqVO());
        assertEquals(new BigDecimal("9007199254740994.00"),result.getTotalAmount());assertEquals(3L,result.getTotalCount());
        assertEquals(2,result.getCategories().size());assertEquals("办公室租金",result.getCategories().get(0).getCostType());
        assertEquals("material",result.getCategories().get(1).getCostType());
        verify(mapper,times(1)).selectMaps(any());verify(mapper,never()).selectSummary(any());
    }
    @Test void classificationRetainsDateTypeSourceFiltersAndIgnoresPageSize() {
        doReturn(Collections.emptyList()).when(mapper).selectMaps(any());
        ProjectCompanyCostPageReqVO req=new ProjectCompanyCostPageReqVO();req.setStartDate(LocalDate.of(2026,11,1));req.setEndDate(LocalDate.of(2026,11,30));
        req.setCostType("办公费");req.setSourceType("MANUAL");req.setPageNo(2);req.setPageSize(1);
        service.summary(req);
        ArgumentCaptor<QueryWrapper> capture=ArgumentCaptor.forClass(QueryWrapper.class);verify(mapper).selectMaps(capture.capture());
        QueryWrapper<?> query=capture.getValue();String sql=query.getSqlSegment();
        assertTrue(sql.contains("occur_date >="));assertTrue(sql.contains("occur_date <="));assertTrue(sql.contains("cost_type ="));assertTrue(sql.contains("source_type ="));
        assertTrue(sql.contains("GROUP BY cost_type"));assertFalse(sql.toLowerCase().contains("limit"));
        assertTrue(query.getParamNameValuePairs().containsValue("MANUAL"));assertTrue(query.getSqlSelect().contains("SUM(COALESCE(net_amount, amount))"));
    }
    @Test void emptyCompanyCostsAreExplicitlyZeroWithNoFakeCategory() {
        doReturn(Collections.emptyList()).when(mapper).selectMaps(any());
        ProjectCompanyCostSummaryRespVO result=service.summary(new ProjectCompanyCostPageReqVO());
        assertEquals(new BigDecimal("0.00"),result.getTotalAmount());assertEquals(0L,result.getTotalCount());assertTrue(result.getCategories().isEmpty());
    }
    @Test void invalidFiltersAndBrokenClassificationFailExplicitly() {
        ProjectCompanyCostPageReqVO req=new ProjectCompanyCostPageReqVO();req.setSourceType("OTHER");
        assertThrows(ServiceException.class,()->service.summary(req));verify(mapper,never()).selectMaps(any());
        doReturn(Collections.singletonList(Collections.emptyMap())).when(mapper).selectMaps(any());
        assertTrue(assertThrows(ServiceException.class,()->service.summary(new ProjectCompanyCostPageReqVO())).getMessage().startsWith("公司成本合计查询失败"));
    }
    @Test void projectProfitSumsExactEffectiveAmountsBeforeRoundingSummary() {
        Map<String, Object> first = new LinkedHashMap<>();
        first.put("contract_amount", "1000");
        first.put("total_cost_amount", "0.00499999");
        first.put("profit_amount", "999.99500001");
        Map<String, Object> second = new LinkedHashMap<>();
        second.put("contract_amount", "10");
        second.put("total_cost_amount", "0.00500000");
        second.put("profit_amount", "9.99500000");
        ProjectReportQueryRespVO response = new ProjectReportQueryRespVO();
        new ProjectReportPresentationRegistry().decorate("profit-rank", response, Arrays.asList(
                new ProjectReportExportRowRespVO().setDimension("项目").setAttributes(first),
                new ProjectReportExportRowRespVO().setDimension("项目").setAttributes(second)), false);
        assertEquals(Arrays.asList("项目金额", "项目成本", "项目利润"), response.getSummaryCards().stream()
                .map(ProjectReportQueryRespVO.SummaryCardRespVO::getTitle).collect(Collectors.toList()));
        assertEquals(Arrays.asList("1010.00", "0.01", "1009.99"), response.getSummaryCards().stream()
                .map(ProjectReportQueryRespVO.SummaryCardRespVO::getValue).collect(Collectors.toList()));
        assertEquals("0.00499999", first.get("total_cost_amount"));
    }
    @Test void typeAndSourceRemainSeparateViewsOfSameProjectCost() {
        Map<String,Object> values=new HashMap<>();values.put("amount","600.00");values.put("ledger_count",1);
        ProjectReportExportRowRespVO type=new ProjectReportExportRowRespVO().setDimension("成本类型").setAttributes(values);
        ProjectReportExportRowRespVO source=new ProjectReportExportRowRespVO().setDimension("来源类型").setAttributes(values);
        ProjectReportQueryRespVO response=new ProjectReportQueryRespVO();new ProjectReportPresentationRegistry().decorate("cost-structure",response,Arrays.asList(type,source),false);
        assertEquals(2,response.getSections().size());assertEquals("支出分类",response.getSections().get(0).getTitle());
        assertEquals(0,new BigDecimal(response.getSummaryCards().get(0).getValue().toString()).compareTo(new BigDecimal("600.00")));
        assertEquals("业务来源",response.getSections().get(1).getTitle());
    }
}
