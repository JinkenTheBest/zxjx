package cn.iocoder.yudao.module.project.dal.mysql.outsourcing;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderItemDO;
import org.apache.ibatis.annotations.Select;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Answers.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class ProjectOutsourcingOrderItemMapperTest {

    private static final Long ORDER_ID = 10L;
    private static final Long TENANT_ID = 20L;

    @AfterEach
    void clearContexts() {
        TenantContextHolder.clear();
    }

    @Test
    void testSelectListByOrderIdForUpdate_sortsCurrentLockingReadById() {
        TenantContextHolder.setTenantId(TENANT_ID);
        ProjectOutsourcingOrderItemMapper mapper = mock(
                ProjectOutsourcingOrderItemMapper.class, CALLS_REAL_METHODS);
        ProjectOutsourcingOrderItemDO first = item(1L);
        ProjectOutsourcingOrderItemDO second = item(2L);
        doReturn(Arrays.asList(second, first)).when(mapper)
                .selectListByOrderIdAndTenantIdForUpdate(ORDER_ID, TENANT_ID);

        List<ProjectOutsourcingOrderItemDO> result = mapper.selectListByOrderIdForUpdate(ORDER_ID);

        assertEquals(Arrays.asList(first, second), result);
        assertEquals(TENANT_ID, TenantContextHolder.getTenantId());
        verify(mapper).selectListByOrderIdAndTenantIdForUpdate(ORDER_ID, TENANT_ID);
    }

    @Test
    void testSelectListByOrderIdForUpdate_emptyCurrentReadRemainsEmpty() {
        TenantContextHolder.setTenantId(TENANT_ID);
        ProjectOutsourcingOrderItemMapper mapper = mock(
                ProjectOutsourcingOrderItemMapper.class, CALLS_REAL_METHODS);
        doReturn(Collections.emptyList()).when(mapper)
                .selectListByOrderIdAndTenantIdForUpdate(ORDER_ID, TENANT_ID);

        List<ProjectOutsourcingOrderItemDO> result = mapper.selectListByOrderIdForUpdate(ORDER_ID);

        assertEquals(Collections.emptyList(), result);
        assertEquals(TENANT_ID, TenantContextHolder.getTenantId());
        verify(mapper).selectListByOrderIdAndTenantIdForUpdate(ORDER_ID, TENANT_ID);
    }

    @Test
    void testSelectListByOrderIdAndTenantIdForUpdate_ordersRowsBeforeLocking()
            throws NoSuchMethodException {
        Method method = ProjectOutsourcingOrderItemMapper.class.getMethod(
                "selectListByOrderIdAndTenantIdForUpdateRaw", Long.class, Long.class);
        String sql = normalizedSql(method);

        assertTrue(sql.endsWith("ORDER BY ID ASC FOR UPDATE"));
    }

    private static String normalizedSql(Method method) {
        return String.join(" ", method.getAnnotation(Select.class).value())
                .replaceAll("\\s+", " ").trim().toUpperCase(Locale.ROOT);
    }

    private static ProjectOutsourcingOrderItemDO item(Long id) {
        return ProjectOutsourcingOrderItemDO.builder().id(id).orderId(ORDER_ID).build();
    }

}
