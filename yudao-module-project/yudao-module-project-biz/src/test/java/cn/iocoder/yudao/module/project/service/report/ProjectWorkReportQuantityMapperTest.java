package cn.iocoder.yudao.module.project.service.report;

import cn.iocoder.yudao.framework.datapermission.core.aop.DataPermissionContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.report.ProjectWorkReportDO;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper;
import cn.iocoder.yudao.module.project.dal.mysql.report.ProjectWorkReportMapper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.AbstractWrapper;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.Test;
import java.util.Collections;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProjectWorkReportQuantityMapperTest {
    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void effectiveQuantityCurrentReadHasNoOrderAndKeepsStatusAndTaskPredicate() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), "quantity"), ProjectWorkReportDO.class);
        ProjectWorkReportMapper mapper = mock(ProjectWorkReportMapper.class, CALLS_REAL_METHODS);
        doAnswer(call -> {
            AbstractWrapper query = call.getArgument(0);
            assertTrue(query.getSqlSegment().endsWith("FOR UPDATE"));
            assertFalse(query.getSqlSegment().contains("ORDER BY"));
            assertTrue(query.getParamNameValuePairs().containsValue("normal"));
            assertTrue(query.getParamNameValuePairs().containsValue(20L));
            assertFalse(DataPermissionContextHolder.get().enable());
            return Collections.emptyList();
        }).when(mapper).selectList(any(Wrapper.class));
        mapper.selectEffectiveForQuantity(Collections.singletonList(20L), true);
        verify(mapper).selectList(any(Wrapper.class));
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void projectProgressCurrentReadHasNoOrderAndKeepsProjectPredicate() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), "progress"), ProjectProcessTaskDO.class);
        ProjectProcessTaskMapper mapper = mock(ProjectProcessTaskMapper.class, CALLS_REAL_METHODS);
        doAnswer(call -> {
            AbstractWrapper query = call.getArgument(0);
            assertTrue(query.getSqlSegment().endsWith("FOR UPDATE"));
            assertFalse(query.getSqlSegment().contains("ORDER BY"));
            assertTrue(query.getParamNameValuePairs().containsValue(10L));
            assertFalse(DataPermissionContextHolder.get().enable());
            return Collections.emptyList();
        }).when(mapper).selectList(any(Wrapper.class));
        mapper.selectListByProjectIdForProgressCurrent(10L);
        verify(mapper).selectList(any(Wrapper.class));
    }
}
