package cn.iocoder.yudao.module.project.service.customer;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectBaseRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.customer.ProjectCustomerDO;
import cn.iocoder.yudao.module.project.dal.mysql.customer.ProjectCustomerMapper;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import org.junit.jupiter.api.*;
import org.mockito.*;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.any;

class ProjectCustomerAssociationServiceTest extends BaseMockitoUnitTest {
    @InjectMocks private ProjectCustomerAssociationService service;
    @Mock private ProjectCustomerMapper mapper;
    @Mock private ProjectOperationLogService logs;
    @BeforeEach void setup() { TenantContextHolder.setTenantId(990601L); }
    @AfterEach void clear() { TenantContextHolder.clear(); SecurityContextHolder.clearContext(); }

    @Test void missingOrInvalidSelectionNeverQueriesOrWrites() {
        for (Long id : Arrays.asList(null, 0L, -1L)) {
            ServiceException failure = assertThrows(ServiceException.class, () -> service.requireCustomer(id));
            assertTrue(failure.getMessage().contains("项目客户关联"));
        }
        verifyNoInteractions(mapper, logs);
    }
    @Test void nameAssemblyBatchesAndClearsUnlinkedLegacyText() {
        ProjectBaseRespVO first = response(10L); ProjectBaseRespVO second = response(10L);
        ProjectBaseRespVO legacy = response(null);
        when(mapper.selectList(any(Wrapper.class))).thenReturn(Collections.singletonList(customer()));
        service.fillNames(Arrays.asList(first, second, legacy));
        assertEquals("当前档案名称", first.getCustomerName());
        assertEquals("当前档案名称", second.getCustomerName());
        assertNull(legacy.getCustomerName());
        assertEquals(10L, first.getCustomerId());
        verify(mapper, times(1)).selectList(any(Wrapper.class));
    }
    @Test void inaccessibleReferenceAndQueryFailureAreExplicit() {
        assertThrows(ServiceException.class, () -> service.requireCustomer(10L));
        assertThrows(ServiceException.class, () -> service.fillNames(Collections.singletonList(response(10L))));
        when(mapper.selectList(any(Wrapper.class))).thenThrow(new DataAccessResourceFailureException("DB unavailable"));
        ServiceException error = assertThrows(ServiceException.class, () -> service.requireCustomer(10L));
        assertTrue(error.getMessage().contains("项目客户关联查询"));
        assertFalse(error.getMessage().contains("DB unavailable"));
    }
    @Test void unchangedCustomerCreatesNoAuditAndAuditFailureIsNotSwallowed() {
        service.recordChange(20L, 10L, customer());
        verifyNoInteractions(logs, mapper);
        LoginUser user = new LoginUser().setId(606L);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null, Collections.emptyList()));
        when(logs.createOperationLog(any())).thenThrow(new IllegalStateException("write failed"));
        ServiceException error = assertThrows(ServiceException.class, () -> service.recordChange(20L, null, customer()));
        assertTrue(error.getMessage().contains("项目客户改挂操作记录"));
    }
    private ProjectCustomerDO customer() { return ProjectCustomerDO.builder().id(10L).customerName("当前档案名称").build(); }
    private ProjectBaseRespVO response(Long id) {
        ProjectBaseRespVO response = new ProjectBaseRespVO(); response.setCustomerId(id);
        response.setCustomerName("旧自由文本"); return response;
    }
}
