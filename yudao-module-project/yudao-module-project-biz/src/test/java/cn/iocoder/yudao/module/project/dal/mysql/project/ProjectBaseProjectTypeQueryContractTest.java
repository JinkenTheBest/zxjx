package cn.iocoder.yudao.module.project.dal.mysql.project;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.mobile.vo.ProjectMobileOptionRespVO;
import cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectBasePageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.Test;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import javax.validation.Validation;
import javax.validation.ValidatorFactory;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ProjectBaseProjectTypeQueryContractTest {
    @Test
    void allProjectQueriesFilterTypeAndOptionProjectionContainsType() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), ProjectBaseDO.class);
        ProjectBaseMapper mapper = mock(ProjectBaseMapper.class, CALLS_REAL_METHODS);
        AtomicReference<LambdaQueryWrapperX<ProjectBaseDO>> captured = new AtomicReference<>();
        doAnswer(invocation -> {
            captured.set(invocation.getArgument(1));
            return new PageResult<ProjectBaseDO>(Collections.emptyList(), 0L);
        }).when(mapper).selectPage(any(ProjectBasePageReqVO.class), any(LambdaQueryWrapperX.class));
        ProjectBasePageReqVO request = new ProjectBasePageReqVO();
        request.setProjectType("PROCESS");
        mapper.selectPage(request);
        assertTypeFilter(captured.get());
        mapper.selectOptionPage(request, 42L);
        assertTypeFilter(captured.get());
        assertTrue(captured.get().getSqlSegment().contains("tenant_id"));
        assertTrue(captured.get().getParamNameValuePairs().containsValue(42L));
        assertTrue(captured.get().getSqlSelect().contains("project_type"));
        mapper.selectOptionsByAuthorizedIds(request, Collections.singletonList(9L));
        assertTypeFilter(captured.get());
        assertTrue(captured.get().getParamNameValuePairs().containsValue(9L));
        assertTrue(captured.get().getSqlSelect().contains("project_type"));
        request.setProjectType(null);
        mapper.selectOptionPage(request, 42L);
        assertFalse(captured.get().getSqlSegment().contains("project_type"));
    }

    @Test
    void projectTypeIsOptionalButRejectsUnknownValuesAndMapsToOption() {
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            ProjectBasePageReqVO request = new ProjectBasePageReqVO();
            assertTrue(factory.getValidator().validate(request).isEmpty());
            for (String type : new String[]{"PROCESS", "REPAIR"}) {
                request.setProjectType(type);
                assertTrue(factory.getValidator().validate(request).isEmpty());
                ProjectMobileOptionRespVO option = BeanUtils.toBean(
                        ProjectBaseDO.builder().id(9L).projectType(type).build(), ProjectMobileOptionRespVO.class);
                assertEquals(type, option.getProjectType());
            }
            request.setProjectType("UNKNOWN");
            assertFalse(factory.getValidator().validate(request).isEmpty());
        }
    }

    @Test
    void authorizedNamesAndApplicationSnapshotsIncludeTypeWithoutExtraQueries() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), ProjectBaseDO.class);
        ProjectBaseMapper mapper = mock(ProjectBaseMapper.class, CALLS_REAL_METHODS);
        AtomicReference<LambdaQueryWrapperX<ProjectBaseDO>> captured = new AtomicReference<>();
        doAnswer(invocation -> {
            captured.set(invocation.getArgument(0));
            return Collections.emptyList();
        }).when(mapper).selectList(any(LambdaQueryWrapperX.class));
        mapper.selectNamesByAuthorizedIds(Collections.singletonList(9L));
        assertTrue(captured.get().getSqlSelect().contains("project_type"));
        doAnswer(invocation -> {
            captured.set(invocation.getArgument(0));
            return null;
        }).when(mapper).selectOne(any(LambdaQueryWrapperX.class));
        TenantContextHolder.setTenantId(42L);
        try {
            mapper.selectByIdForApplication(9L);
            assertTrue(captured.get().getSqlSelect().contains("project_type"));
            assertTrue(captured.get().getSqlSegment().contains("tenant_id"));
            assertTrue(captured.get().getParamNameValuePairs().containsValue(42L));
            mapper.selectByIdForApplicationForUpdate(9L);
            assertTrue(captured.get().getSqlSelect().contains("project_type"));
            assertTrue(captured.get().getSqlSegment().contains("FOR UPDATE"));
            assertTrue(captured.get().getParamNameValuePairs().containsValue(42L));
        } finally {
            TenantContextHolder.clear();
        }
    }

    private void assertTypeFilter(LambdaQueryWrapperX<ProjectBaseDO> query) {
        assertTrue(query.getSqlSegment().contains("project_type"));
        assertTrue(query.getParamNameValuePairs().containsValue("PROCESS"));
    }
}
