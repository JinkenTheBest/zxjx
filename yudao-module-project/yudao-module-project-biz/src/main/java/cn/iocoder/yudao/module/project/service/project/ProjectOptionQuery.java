package cn.iocoder.yudao.module.project.service.project;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectBasePageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.util.Objects;

/** 登录用户可选当前租户全部项目；不扩展项目详情、业务数据或操作权限。 */
@Service
public class ProjectOptionQuery {

    @Resource
    private ProjectBaseMapper projectBaseMapper;

    public PageResult<ProjectBaseDO> getProjectPage(Long loginUserId, ProjectBasePageReqVO query) {
        Objects.requireNonNull(loginUserId, "loginUserId");
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        // 仅精简选项跳过部门/人员数据范围，SQL 仍显式限定当前租户并保留逻辑删除过滤。
        return DataPermissionUtils.executeIgnore(() -> projectBaseMapper.selectOptionPage(query, tenantId));
    }
}
