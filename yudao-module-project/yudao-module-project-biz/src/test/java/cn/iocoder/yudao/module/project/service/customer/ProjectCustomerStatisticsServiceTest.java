package cn.iocoder.yudao.module.project.service.customer;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.customer.vo.*;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.dao.DataAccessResourceFailureException;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.any;

class ProjectCustomerStatisticsServiceTest extends BaseMockitoUnitTest {
    @InjectMocks private ProjectCustomerStatisticsService statistics;
    @Mock private ProjectBaseMapper projects;
    @Mock private ProjectCustomerService customers;

    @BeforeAll
    static void initializeProjectQueryColumns() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(),
                "ProjectCustomerStatisticsServiceTest"), ProjectBaseDO.class);
    }

    @Test void sumsEachVisibleProjectOnceUsingProjectAmountMinusCostAndEmptyCustomerIsZero() {
        when(projects.selectList(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class)))
                .thenReturn(Arrays.asList(project(1L, "150", "50"), project(2L, "10", "30")));
        ProjectCustomerRespVO first = customer(7L), empty = customer(8L);
        statistics.fillStatistics(Arrays.asList(first, empty));
        assertEquals(2L, first.getProjectCount());
        decimal("80", first.getTotalCostAmount()); decimal("80", first.getProfitAmount());
        assertEquals(0L, empty.getProjectCount());
        decimal("0", empty.getTotalCostAmount()); decimal("0", empty.getProfitAmount());
    }

    @Test void failureMustNotBecomeEmptyStatistics() {
        when(projects.selectList(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class)))
                .thenThrow(new DataAccessResourceFailureException("数据库不可用"));
        ServiceException error = assertThrows(ServiceException.class,
                () -> statistics.fillStatistics(Collections.singletonList(customer(7L))));
        assertTrue(error.getMessage().contains("客户经营汇总查询"));
    }

    @Test void pageUsesCustomerIdAndReturnsCalculatedProfitWithNoInternalFields() {
        when(projects.selectPage(any(cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectBasePageReqVO.class)))
                .thenReturn(new PageResult<>(Collections.singletonList(project(1L, "150", "50")), 1L));
        ProjectCustomerProjectPageReqVO request = new ProjectCustomerProjectPageReqVO(); request.setCustomerId(7L);
        PageResult<ProjectCustomerProjectRespVO> page = statistics.getProjectPage(request);
        assertNotNull(page); assertEquals(1L, page.getTotal());
        decimal("100", page.getList().get(0).getProfitAmount());
        verify(customers).getCustomer(7L);
        verify(projects).selectPage(argThat((cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectBasePageReqVO query)
                -> Long.valueOf(7).equals(query.getCustomerId())));
    }

    @Test void emptyCustomerPageDoesNotQueryAllProjects() {
        statistics.fillStatistics(Collections.emptyList()); verifyNoInteractions(projects);
    }

    private ProjectCustomerRespVO customer(Long id) { ProjectCustomerRespVO row = new ProjectCustomerRespVO(); row.setId(id); return row; }
    private ProjectBaseDO project(Long id, String projectAmount, String cost) {
        return ProjectBaseDO.builder().id(id).customerId(7L).contractAmount(new BigDecimal(projectAmount))
                .receivedAmount(new BigDecimal("30"))
                .totalCostAmount(new BigDecimal(cost)).profitAmount(new BigDecimal("9999")).build();
    }
    private void decimal(String expected, BigDecimal actual) { assertNotNull(actual); assertEquals(0, new BigDecimal(expected).compareTo(actual)); }
}
