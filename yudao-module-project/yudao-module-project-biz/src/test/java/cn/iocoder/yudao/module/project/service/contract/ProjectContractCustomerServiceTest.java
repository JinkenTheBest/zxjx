package cn.iocoder.yudao.module.project.service.contract;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.controller.admin.contract.vo.ProjectContractRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.customer.ProjectCustomerDO;
import cn.iocoder.yudao.module.project.dal.mysql.customer.ProjectCustomerMapper;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.springframework.dao.DataAccessResourceFailureException;

import java.util.Arrays;
import java.util.Collections;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ProjectContractCustomerServiceTest extends BaseMockitoUnitTest {
    @InjectMocks private ProjectContractCustomerService service;
    @Mock private ProjectCustomerMapper mapper;

    @BeforeEach
    void setup() {
        TenantContextHolder.setTenantId(166L);
        Configuration configuration = new Configuration(); configuration.setMapUnderscoreToCamelCase(true);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(configuration, "contract-customer"), ProjectCustomerDO.class);
    }

    @AfterEach void cleanup() { TenantContextHolder.clear(); }

    @Test void optionalCustomerDoesNotQuery() {
        service.validateCustomer(null);
        verifyNoInteractions(mapper);
    }

    @Test void rejectsNonPositiveCustomer() {
        assertServiceException(() -> service.validateCustomer(0L), CUSTOMER_PARAMETER_INVALID, "合同客户保存", "客户编号必须大于0");
        verifyNoInteractions(mapper);
    }

    @Test void rejectsMissingOrOtherTenantCustomer() {
        when(mapper.selectList(any(Wrapper.class))).thenReturn(Collections.emptyList());
        assertServiceException(() -> service.validateCustomer(9L), CUSTOMER_NOT_EXISTS, "合同客户保存");
        ArgumentCaptor<Wrapper<ProjectCustomerDO>> query = ArgumentCaptor.forClass(Wrapper.class);
        verify(mapper).selectList(query.capture());
        LambdaQueryWrapper<?> wrapper = (LambdaQueryWrapper<?>) query.getValue();
        assertTrue(wrapper.getSqlSegment().contains("tenant_id"));
        assertTrue(wrapper.getParamNameValuePairs().containsValue(166L));
        assertTrue(wrapper.getParamNameValuePairs().values().stream().anyMatch(value -> value.toString().contains("9")));
    }

    @Test void acceptsExistingCustomerAndFillsNamesInOneQuery() {
        ProjectCustomerDO customer = new ProjectCustomerDO();
        customer.setId(9L); customer.setCustomerName("客户甲");
        when(mapper.selectList(any(Wrapper.class))).thenReturn(Collections.singletonList(customer));
        service.validateCustomer(9L);
        clearInvocations(mapper);
        ProjectContractRespVO first = new ProjectContractRespVO(); first.setCustomerId(9L);
        ProjectContractRespVO second = new ProjectContractRespVO(); second.setCustomerId(9L);
        ProjectContractRespVO optional = new ProjectContractRespVO();
        service.fillNames(Arrays.asList(first, second, optional));
        assertEquals("客户甲", first.getCustomerName());
        assertEquals("客户甲", second.getCustomerName());
        assertNull(optional.getCustomerName());
        verify(mapper, times(1)).selectList(any(Wrapper.class));
    }

    @Test void databaseFailureIsExplicitBusinessFailure() {
        when(mapper.selectList(any(Wrapper.class))).thenThrow(new DataAccessResourceFailureException("offline"));
        assertServiceException(() -> service.validateCustomer(9L), CUSTOMER_QUERY_FAILED, "合同客户保存");
    }
}
