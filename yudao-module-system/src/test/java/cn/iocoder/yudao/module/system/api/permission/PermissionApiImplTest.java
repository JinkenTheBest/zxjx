package cn.iocoder.yudao.module.system.api.permission;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.system.service.permission.PermissionService;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.Set;

import static cn.iocoder.yudao.framework.common.util.collection.SetUtils.asSet;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PermissionApiImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private PermissionApiImpl permissionApi;

    @Mock
    private PermissionService permissionService;

    @Test
    void testGetUserRoleIdListByUserId() {
        Long userId = 100L;
        Set<Long> roleIds = asSet(10L, 20L);
        when(permissionService.getUserRoleIdListByUserId(eq(userId))).thenReturn(roleIds);

        Set<Long> result = permissionApi.getUserRoleIdListByUserId(userId);

        assertEquals(roleIds, result);
        verify(permissionService).getUserRoleIdListByUserId(eq(userId));
    }

}
