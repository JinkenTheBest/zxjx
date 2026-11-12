package cn.iocoder.yudao.module.project.dal.mysql.cost;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.ledger.vo.ProjectCostLedgerPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostLedgerServiceImpl;
import org.springframework.test.util.ReflectionTestUtils;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.conditions.AbstractWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.Test;
import java.util.Collections;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ProjectCostLedgerClassificationQueryTest {
    @Test void laborFilterIncludesHistoricalReworkWithoutIncludingOtherCustomTypes() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), ProjectCostLedgerDO.class);
        ProjectCostLedgerMapper mapper = mock(ProjectCostLedgerMapper.class);
        ProjectCostLedgerServiceImpl service = new ProjectCostLedgerServiceImpl();
        ReflectionTestUtils.setField(service, "projectCostLedgerMapper", mapper);
        ProjectCostLedgerPageReqVO request = new ProjectCostLedgerPageReqVO(); request.setCostType("labor");
        doAnswer(call -> {
            Wrapper<ProjectCostLedgerDO> wrapper = call.getArgument(1);
            String sql = wrapper.getSqlSegment();
            assertTrue(sql.contains("cost_type") && sql.contains("source_type") && sql.contains("OR"), sql);
            java.util.Map<String, Object> params = ((AbstractWrapper<?, ?, ?>) wrapper).getParamNameValuePairs();
            assertTrue(params.containsValue("labor"));
            assertTrue(params.containsValue("rework_record"));
            assertTrue(params.containsValue("rework"));
            return new PageResult<>(Collections.emptyList(), 0L);
        }).when(mapper).selectPage(same(request), any(Wrapper.class));
        service.getCostLedgerPage(request);
    }
    @Test void projectCostRefreshUsesSameEffectiveSourcesAsFinancialReports() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), ProjectCostLedgerDO.class);
        ProjectCostLedgerMapper mapper = mock(ProjectCostLedgerMapper.class, CALLS_REAL_METHODS);
        doReturn(java.util.Arrays.asList(
                row("material_requisition", "material", "10"),
                row("rework_record", "rework", "5"),
                row("outsourcing_reconciliation", "outsourcing_loss", "8"),
                row("project_purchase_inbound", "purchase", "9"),
                row("work_report", "labor", "0")))
                .when(mapper).selectList(any(Wrapper.class));
        assertEquals(0, mapper.sumAmountByProjectId(1L).compareTo(new java.math.BigDecimal("15")));
    }
    @Test void unfilteredCostPageExcludesNonCostSourcesBeforePagination() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), ProjectCostLedgerDO.class);
        ProjectCostLedgerMapper mapper = mock(ProjectCostLedgerMapper.class);
        ProjectCostLedgerServiceImpl service = new ProjectCostLedgerServiceImpl();
        ReflectionTestUtils.setField(service, "projectCostLedgerMapper", mapper);
        ProjectCostLedgerPageReqVO request = new ProjectCostLedgerPageReqVO(); request.setProjectId(1L);
        doAnswer(call -> {
            Wrapper<ProjectCostLedgerDO> wrapper = call.getArgument(1);
            String sql = wrapper.getSqlSegment();
            assertTrue(sql.contains("source_type") && sql.contains("cost_type"), sql);
            java.util.Collection<Object> params = ((AbstractWrapper<?, ?, ?>) wrapper).getParamNameValuePairs().values();
            assertTrue(params.contains("project_purchase_inbound"));
            assertTrue(params.contains("project_purchase_inbound_reverse"));
            assertTrue(params.contains("work_report"));
            assertTrue(params.contains("outsourcing_loss"));
            return new PageResult<>(Collections.emptyList(), 0L);
        }).when(mapper).selectPage(same(request), any(Wrapper.class));
        service.getCostLedgerPage(request);
        verify(mapper).selectPage(same(request), any(Wrapper.class));
    }
    private ProjectCostLedgerDO row(String source, String type, String amount) {
        return ProjectCostLedgerDO.builder().projectId(1L).sourceType(source).costType(type)
                .amount(new java.math.BigDecimal(amount)).build();
    }
}
