package cn.iocoder.yudao.framework.tenant.core.service;

import cn.iocoder.yudao.framework.common.biz.system.tenant.TenantCommonApi;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class TenantFrameworkServiceImplTest {

    @Test
    void validTenant_refreshesStatusImmediately() {
        TenantCommonApi tenantApi = mock(TenantCommonApi.class);
        TenantFrameworkServiceImpl tenantService = new TenantFrameworkServiceImpl(tenantApi);

        tenantService.validTenant(1L);
        doThrow(new ServiceException()).when(tenantApi).validateTenant(1L);

        assertThrows(ServiceException.class, () -> tenantService.validTenant(1L));
        verify(tenantApi, times(2)).validateTenant(1L);
    }

}
