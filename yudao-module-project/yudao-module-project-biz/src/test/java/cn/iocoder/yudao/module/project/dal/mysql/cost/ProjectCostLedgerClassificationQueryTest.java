package cn.iocoder.yudao.module.project.dal.mysql.cost;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.module.project.controller.admin.ledger.vo.ProjectCostLedgerPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostApplyDO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostLedgerDO;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostLedgerServiceImpl;
import org.springframework.test.util.ReflectionTestUtils;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.conditions.AbstractWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.core.plugins.IgnoreStrategy;
import com.baomidou.mybatisplus.core.plugins.InterceptorIgnoreHelper;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.apache.ibatis.executor.Executor;
import org.junit.jupiter.api.Test;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.session.RowBounds;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
    @Test void refreshedProjectCostIncludesOnlyConfirmedFeeFacts() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), ProjectCostLedgerDO.class);
        ProjectCostLedgerMapper mapper = mock(ProjectCostLedgerMapper.class, CALLS_REAL_METHODS);
        ProjectCostLedgerDO superseded = row("cost_apply", "travel", "10");
        superseded.setSourceId(2L);
        ProjectCostLedgerDO confirmed = row("cost_apply", "travel", "11.12345678");
        confirmed.setSourceId(3L);
        doReturn(java.util.Arrays.asList(superseded, confirmed, row("material_requisition", "material", "20")))
                .when(mapper).selectList(any(Wrapper.class));
        doReturn(Collections.singletonList(3L)).when(mapper)
                .selectConfirmedCostApplyIds(9L, java.util.Arrays.asList(2L, 3L), true);
        TenantContextHolder.setTenantId(9L);
        try {
            assertEquals(new java.math.BigDecimal("31.12345678"), mapper.sumAmountByProjectId(1L));
        } finally {
            TenantContextHolder.clear();
        }
    }

    @Test
    void confirmedFeeCurrentReadPreservesShareLockAndBindsTenant() {
        MybatisConfiguration configuration = new MybatisConfiguration();
        configuration.addMapper(ProjectCostLedgerMapper.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(configuration, ""), ProjectCostApplyDO.class);
        MappedStatement statement = configuration.getMappedStatement(
                ProjectCostLedgerMapper.class.getName() + ".selectConfirmedCostApplyIds");
        TenantLineInnerInterceptor tenantInterceptor =
                new TenantLineInnerInterceptor(new TenantDatabaseInterceptor(new TenantProperties()));
        ProjectCostLedgerMapper mapper = mock(ProjectCostLedgerMapper.class, CALLS_REAL_METHODS);
        doAnswer(invocation -> {
            Map<String, Object> args = new HashMap<>();
            args.put("tenantId", invocation.getArgument(0));
            args.put("sourceIds", invocation.getArgument(1));
            args.put("currentRead", invocation.getArgument(2));
            BoundSql query = statement.getBoundSql(args);
            tenantInterceptor.beforeQuery(mock(Executor.class), statement, args, RowBounds.DEFAULT, null, query);
            String sql = query.getSql().trim().replaceAll("\\s+", " ");
            assertTrue(sql.contains("WHERE tenant_id = ? AND deleted = 0 AND approval_status = 'confirmed'"), sql);
            assertTrue(sql.endsWith("ORDER BY id FOR SHARE"), sql);
            assertEquals("tenantId", query.getParameterMappings().get(0).getProperty());
            assertEquals(9L, args.get("tenantId"));
            return Collections.singletonList(2L);
        }).when(mapper).selectConfirmedCostApplyIds(eq(9L), eq(Collections.singletonList(2L)), eq(true));

        ProjectCostLedgerDO fee = row("cost_apply", "travel", "1");
        fee.setSourceId(2L);
        List<ProjectCostLedgerDO> rows = Collections.singletonList(fee);
        TenantContextHolder.clear();
        assertThrows(NullPointerException.class, () -> mapper.retainConfirmedCostApplyRows(rows, true));
        verify(mapper, never()).selectConfirmedCostApplyIds(any(), anyList(), anyBoolean());

        TenantContextHolder.setTenantId(9L);
        InterceptorIgnoreHelper.handle(IgnoreStrategy.builder().dataPermission(true).build());
        try {
            assertEquals(rows, mapper.retainConfirmedCostApplyRows(rows, true));
        } finally {
            TenantContextHolder.clear();
            InterceptorIgnoreHelper.clearIgnoreStrategy();
        }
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
