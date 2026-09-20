package cn.iocoder.yudao.module.project.dal.mysql.material;

import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockBalanceDO;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.AbstractWrapper;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Answers.CALLS_REAL_METHODS;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class ProjectStockBalanceMapperTest {

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void testSelectAnyByProjectAndWarehouse_filtersOnlyProjectAndWarehouseWithoutLock() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
                ProjectStockBalanceDO.class);
        ProjectStockBalanceMapper mapper = mock(ProjectStockBalanceMapper.class, CALLS_REAL_METHODS);
        ProjectStockBalanceDO expected = ProjectStockBalanceDO.builder().id(1L).build();
        doReturn(expected).when(mapper).selectOne(any(Wrapper.class));

        ProjectStockBalanceDO actual = mapper.selectAnyByProjectAndWarehouse(10L, "WH-A");

        assertEquals(expected, actual);
        ArgumentCaptor<Wrapper> queryCaptor = ArgumentCaptor.forClass(Wrapper.class);
        verify(mapper).selectOne(queryCaptor.capture());
        AbstractWrapper<?, ?, ?> query = (AbstractWrapper<?, ?, ?>) queryCaptor.getValue();
        String sql = query.getSqlSegment().toUpperCase(Locale.ROOT);
        assertTrue(query.getParamNameValuePairs().containsValue(10L));
        assertTrue(query.getParamNameValuePairs().containsValue("WH-A"));
        assertTrue(sql.contains("PROJECT_ID"));
        assertTrue(sql.contains("WAREHOUSE_CODE"));
        assertTrue(sql.endsWith("LIMIT 1"));
        assertFalse(sql.contains("MATERIAL_ID"));
        assertFalse(sql.contains("CURRENT_QTY"));
        assertFalse(sql.contains("AVAILABLE_QTY"));
        assertFalse(sql.contains("FOR UPDATE"));
    }

}
