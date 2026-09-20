package cn.iocoder.yudao.module.project.service.process;

import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessTaskRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTemplateDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTemplateMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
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

/** 补齐已通过工序归属校验的展示信息，不向移动端开放用户/部门管理接口。 */
@Component
public class ProjectProcessTaskResponseAssembler {

    @Resource
    private ProjectBaseMapper projectBaseMapper;
    @Resource
    private ProjectProcessTemplateMapper processTemplateMapper;
    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private DeptApi deptApi;

    public List<ProjectProcessTaskRespVO> assemble(List<ProjectProcessTaskDO> authorizedTasks) {
        if (authorizedTasks.isEmpty()) {
            return Collections.emptyList();
        }
        List<Long> projectIds = ids(authorizedTasks, ProjectProcessTaskDO::getProjectId);
        // 项目负责人不一定是工序负责人。只读已授权工序关联项目的名称/编号，仍保留租户过滤。
        List<ProjectBaseDO> projects = projectBaseMapper.selectNamesByAuthorizedIds(projectIds);
        Map<Long, ProjectBaseDO> projectMap = projects.stream()
                .collect(Collectors.toMap(ProjectBaseDO::getId, Function.identity()));
        List<Long> templateIds = ids(authorizedTasks, ProjectProcessTaskDO::getTemplateId);
        List<ProjectProcessTemplateDO> templates = templateIds.isEmpty() ? Collections.emptyList()
                : processTemplateMapper.selectBatchIds(templateIds);
        Map<Long, ProjectProcessTemplateDO> templateMap = templates.stream()
                .collect(Collectors.toMap(ProjectProcessTemplateDO::getId, Function.identity()));
        Map<Long, AdminUserRespDTO> users = adminUserApi.getUserMap(ids(authorizedTasks, ProjectProcessTaskDO::getOwnerUserId));
        Map<Long, DeptRespDTO> depts = deptApi.getDeptMap(ids(authorizedTasks, ProjectProcessTaskDO::getOwnerDeptId));
        return authorizedTasks.stream().map(task -> {
            ProjectProcessTaskRespVO response = BeanUtils.toBean(task, ProjectProcessTaskRespVO.class);
            ProjectBaseDO project = projectMap.get(task.getProjectId());
            if (project != null) {
                response.setProjectName(project.getProjectName());
                response.setProjectCode(project.getProjectCode());
            }
            ProjectProcessTemplateDO template = templateMap.get(task.getTemplateId());
            if (template != null) response.setTemplateName(template.getTemplateName());
            AdminUserRespDTO user = users.get(task.getOwnerUserId());
            if (user != null) response.setOwnerUserName(user.getNickname());
            DeptRespDTO dept = depts.get(task.getOwnerDeptId());
            if (dept != null) response.setOwnerDeptName(dept.getName());
            return response;
        }).collect(Collectors.toList());
    }

    private List<Long> ids(List<ProjectProcessTaskDO> tasks, Function<ProjectProcessTaskDO, Long> field) {
        return tasks.stream().map(field).filter(Objects::nonNull).distinct().collect(Collectors.toList());
    }
}
