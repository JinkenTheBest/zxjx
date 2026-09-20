package cn.iocoder.yudao.module.project.service.report;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectBasePageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.report.ProjectWorkReportDO;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.report.ProjectWorkReportMapper;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/** 报工筛选只查询当前用户可见报工关联的项目，不依赖项目负责人身份。 */
@Service
public class ProjectMyWorkReportProjectQuery {

    @Resource
    private ProjectWorkReportMapper workReportMapper;
    @Resource
    private ProjectBaseMapper projectBaseMapper;

    public PageResult<ProjectBaseDO> getProjectPage(Long loginUserId, ProjectBasePageReqVO query) {
        Objects.requireNonNull(loginUserId, "loginUserId");
        List<Long> projectIds = workReportMapper.selectMyProjectIds(loginUserId).stream()
                .map(ProjectWorkReportDO::getProjectId).filter(Objects::nonNull)
                .distinct().collect(Collectors.toList());
        return projectBaseMapper.selectOptionsByAuthorizedIds(query, projectIds);
    }
}
