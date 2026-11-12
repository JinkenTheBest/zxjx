package cn.iocoder.yudao.module.project.service.report;

import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectWorkReportRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.report.ProjectWorkReportDO;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 仅补齐已通过报工归属校验的记录名称，不改变报工查询范围。 */
@Component
public class ProjectWorkReportResponseAssembler {

    @Resource
    private ProjectBaseMapper projectBaseMapper;
    @Resource
    private ProjectProcessTaskMapper processTaskMapper;
    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private DeptApi deptApi;

    public List<ProjectWorkReportRespVO> assemble(List<ProjectWorkReportDO> authorizedReports) {
        if (authorizedReports.isEmpty()) return Collections.emptyList();
        List<Long> projectIds = ids(authorizedReports, ProjectWorkReportDO::getProjectId);
        Map<Long, ProjectBaseDO> projects = projectIds.isEmpty() ? Collections.emptyMap()
                : projectBaseMapper.selectNamesByAuthorizedIds(projectIds).stream()
                .collect(Collectors.toMap(ProjectBaseDO::getId, Function.identity()));
        List<Long> taskIds = ids(authorizedReports, ProjectWorkReportDO::getProcessTaskId);
        Map<Long, ProjectProcessTaskDO> tasks = taskIds.isEmpty() ? Collections.emptyMap()
                : processTaskMapper.selectFactsByAuthorizedReportTaskIds(taskIds).stream()
                .collect(Collectors.toMap(ProjectProcessTaskDO::getId, Function.identity()));
        List<Long> userIds = ids(authorizedReports, ProjectWorkReportDO::getReportUserId);
        Map<Long, AdminUserRespDTO> users = userIds.isEmpty() ? Collections.emptyMap()
                : adminUserApi.getUserMap(userIds);
        List<Long> deptIds = ids(authorizedReports, ProjectWorkReportDO::getReportDeptId);
        Map<Long, DeptRespDTO> depts = deptIds.isEmpty() ? Collections.emptyMap() : deptApi.getDeptMap(deptIds);
        return authorizedReports.stream().map(report -> {
            ProjectWorkReportRespVO response = BeanUtils.toBean(report, ProjectWorkReportRespVO.class);
            ProjectBaseDO project = projects.get(report.getProjectId());
            if (project != null) {
                response.setProjectName(project.getProjectName());
                response.setProjectCode(project.getProjectCode());
            }
            ProjectProcessTaskDO task = tasks.get(report.getProcessTaskId());
            if (task != null) {
                response.setProcessName(task.getProcessName());
                response.setProcessStatus(task.getStatus());
                response.setCurrentProgressPercent(task.getProgressPercent());
            }
            AdminUserRespDTO user = users.get(report.getReportUserId());
            if (user != null) response.setReportUserName(user.getNickname());
            DeptRespDTO dept = depts.get(report.getReportDeptId());
            if (dept != null) response.setReportDeptName(dept.getName());
            return response;
        }).collect(Collectors.toList());
    }

    private List<Long> ids(List<ProjectWorkReportDO> reports, Function<ProjectWorkReportDO, Long> field) {
        return reports.stream().map(field).filter(Objects::nonNull).distinct().collect(Collectors.toList());
    }
}
