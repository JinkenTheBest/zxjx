package cn.iocoder.yudao.module.project.service.process;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectBasePageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/** 我的工序筛选选项使用任务归属，不要求工序负责人同时是项目负责人。 */
@Service
public class ProjectMyProcessProjectQuery {

    @Resource
    private ProjectProcessTaskMapper processTaskMapper;
    @Resource
    private ProjectBaseMapper projectBaseMapper;

    public PageResult<ProjectBaseDO> getProjectPage(Long loginUserId, ProjectBasePageReqVO query) {
        Objects.requireNonNull(loginUserId, "loginUserId");
        // 此查询保留任务数据权限和租户过滤，归属用户只能由登录上下文传入。
        List<Long> projectIds = processTaskMapper.selectMyProjectIds(loginUserId).stream()
                .map(ProjectProcessTaskDO::getProjectId).filter(Objects::nonNull)
                .distinct().collect(Collectors.toList());
        return projectBaseMapper.selectOptionsByAuthorizedIds(query, projectIds);
    }
}
