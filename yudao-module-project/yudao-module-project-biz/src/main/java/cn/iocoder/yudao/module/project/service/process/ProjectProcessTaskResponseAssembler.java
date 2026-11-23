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
import cn.iocoder.yudao.module.project.domain.finance.ProjectTaxMoney;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.time.LocalDate;
import java.time.ZoneId;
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
    private cn.iocoder.yudao.module.project.dal.mysql.labor.ProjectProcessLaborMapper processLaborMapper;

    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");

    @Resource
    private cn.iocoder.yudao.module.project.service.report.ProjectWorkReportQuantityService quantityService;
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
        Map<Long, cn.iocoder.yudao.module.project.service.report.ProjectWorkReportQuantityService.Summary> quantities =
                quantityService.summarizeAuthorizedTasks(authorizedTasks);
        Map<Long, java.math.BigDecimal> additions = processLaborMapper.selectByTaskIds(ids(authorizedTasks, ProjectProcessTaskDO::getId)).stream()
                .filter(row -> "additional".equals(row.getKind())).collect(Collectors.groupingBy(
                        cn.iocoder.yudao.module.project.dal.dataobject.labor.ProjectProcessLaborDO::getProcessTaskId,
                        Collectors.reducing(java.math.BigDecimal.ZERO,
                                row -> ProjectTaxMoney.effective(row.getAmount(), row.getNetAmount()), java.math.BigDecimal::add)));
        LocalDate today = LocalDate.now(BUSINESS_ZONE);
        return authorizedTasks.stream().map(task -> {
            ProjectProcessTaskRespVO response = BeanUtils.toBean(task, ProjectProcessTaskRespVO.class);
            cn.iocoder.yudao.module.project.service.report.ProjectWorkReportQuantityService.Summary quantity = quantities.get(task.getId());
            java.math.BigDecimal addition = additions.getOrDefault(task.getId(), java.math.BigDecimal.ZERO);
            response.setAdditionalLaborAmount(addition);
            java.math.BigDecimal initial = ProjectTaxMoney.effective(task.getInitialLaborAmount(), task.getNetInitialLaborAmount());
            response.setTotalLaborAmount(initial == null ? null : initial.add(addition));
            response.setReportedQty(quantity.getReportedQty());
            response.setRemainingQty(quantity.getRemainingQty());
            response.setQuantitySummaryError(quantity.getError());
            Long days = ProjectProcessOverduePolicy.days(task.getPlanFinishDate(), task.getStatus(), task.getFinishTime(), today);
            response.setOverdueDays(days);
            response.setOverdue(days == null ? null : days > 0);
            ProjectBaseDO project = projectMap.get(task.getProjectId());
            if (project != null) {
                response.setProjectName(project.getProjectName());
                response.setProjectCode(project.getProjectCode());
                response.setProjectType(project.getProjectType());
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
