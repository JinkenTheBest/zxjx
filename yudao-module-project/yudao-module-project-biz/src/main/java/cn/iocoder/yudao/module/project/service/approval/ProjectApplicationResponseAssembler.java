package cn.iocoder.yudao.module.project.service.approval;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.cost.vo.ProjectCostApplyRespVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionRespVO;
import cn.iocoder.yudao.module.project.controller.admin.plan.vo.ProjectPlanApprovalRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper;
import cn.iocoder.yudao.module.project.service.plan.ProjectPlanPurchaseItemService;
import cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler;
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

/** 仅补齐已授权费用、领料和计划申请的关联名称，不改变申请查询范围。 */
@Component
public class ProjectApplicationResponseAssembler {

    @Resource
    private ProjectResponseNameAssembler projectResponseNameAssembler;
    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private DeptApi deptApi;
    @Resource
    private ProjectPlanApprovalMapper planApprovalMapper;

    public ProjectCostApplyRespVO fillCosts(ProjectCostApplyRespVO response) {
        if (response != null) fillCosts(Collections.singletonList(response));
        return response;
    }

    public PageResult<ProjectCostApplyRespVO> fillCosts(PageResult<ProjectCostApplyRespVO> page) {
        if (page != null) fillCosts(page.getList());
        return page;
    }

    public List<ProjectCostApplyRespVO> fillCosts(List<ProjectCostApplyRespVO> responses) {
        if (responses == null || responses.isEmpty()) return responses;
        projectResponseNameAssembler.fill(responses);
        Map<Long, AdminUserRespDTO> users = users(ids(responses, ProjectCostApplyRespVO::getApplicantUserId));
        Map<Long, DeptRespDTO> depts = depts(ids(responses, ProjectCostApplyRespVO::getApplicantDeptId));
        Map<Long, ProjectPlanApprovalDO> plans = plans(ids(responses, ProjectCostApplyRespVO::getPlanApprovalId));
        for (ProjectCostApplyRespVO response : responses) {
            if (response == null) continue;
            AdminUserRespDTO user = users.get(response.getApplicantUserId());
            DeptRespDTO dept = depts.get(response.getApplicantDeptId());
            ProjectPlanApprovalDO plan = plans.get(response.getPlanApprovalId());
            response.setApplicantUserName(user == null ? null : user.getNickname());
            response.setApplicantDeptName(dept == null ? null : dept.getName());
            response.setPlanApprovalNo(plan == null ? null : plan.getPlanNo());
        }
        return responses;
    }

    public ProjectPlanApprovalRespVO fillPlans(ProjectPlanApprovalRespVO response) {
        if (response != null) fillPlans(Collections.singletonList(response));
        return response;
    }

    public PageResult<ProjectPlanApprovalRespVO> fillPlans(PageResult<ProjectPlanApprovalRespVO> page) {
        if (page != null) fillPlans(page.getList());
        return page;
    }

    public List<ProjectPlanApprovalRespVO> fillPlans(List<ProjectPlanApprovalRespVO> responses) {
        if (responses == null || responses.isEmpty()) return responses;
        projectResponseNameAssembler.fill(responses);
        Map<Long, AdminUserRespDTO> users = users(ids(responses, ProjectPlanApprovalRespVO::getApplicantUserId));
        Map<Long, DeptRespDTO> depts = depts(ids(responses, ProjectPlanApprovalRespVO::getApplicantDeptId));
        for (ProjectPlanApprovalRespVO response : responses) {
            if (response == null) continue;
            if (ProjectPlanPurchaseItemService.isPurchase(response.getPlanType())) {
                response.setBudgetTaxRate(null);
                response.setNetBudget(null);
            }
            AdminUserRespDTO user = users.get(response.getApplicantUserId());
            DeptRespDTO dept = depts.get(response.getApplicantDeptId());
            response.setApplicantUserName(user == null ? null : user.getNickname());
            response.setApplicantDeptName(dept == null ? null : dept.getName());
        }
        return responses;
    }

    public List<ProjectMaterialRequisitionRespVO> fillMaterials(List<ProjectMaterialRequisitionRespVO> responses) {
        if (responses == null || responses.isEmpty()) return responses;
        projectResponseNameAssembler.fill(responses);
        Map<Long, AdminUserRespDTO> users = users(ids(responses, ProjectMaterialRequisitionRespVO::getApplicantUserId));
        Map<Long, DeptRespDTO> depts = depts(ids(responses, ProjectMaterialRequisitionRespVO::getApplicantDeptId));
        Map<Long, ProjectPlanApprovalDO> plans = plans(ids(responses, ProjectMaterialRequisitionRespVO::getPlanApprovalId));
        for (ProjectMaterialRequisitionRespVO response : responses) {
            if (response == null) continue;
            AdminUserRespDTO user = users.get(response.getApplicantUserId());
            DeptRespDTO dept = depts.get(response.getApplicantDeptId());
            ProjectPlanApprovalDO plan = plans.get(response.getPlanApprovalId());
            response.setApplicantUserName(user == null ? null : user.getNickname());
            response.setApplicantDeptName(dept == null ? null : dept.getName());
            response.setPlanApprovalNo(plan == null ? null : plan.getPlanNo());
        }
        return responses;
    }

    private Map<Long, AdminUserRespDTO> users(List<Long> ids) {
        return ids.isEmpty() ? Collections.emptyMap() : adminUserApi.getUserMap(ids);
    }

    private Map<Long, DeptRespDTO> depts(List<Long> ids) {
        return ids.isEmpty() ? Collections.emptyMap() : deptApi.getDeptMap(ids);
    }

    private Map<Long, ProjectPlanApprovalDO> plans(List<Long> ids) {
        if (ids.isEmpty()) return Collections.emptyMap();
        // 保留普通计划查询的租户/数据范围过滤；关联不可见时仅留空，不扩大可读范围。
        return planApprovalMapper.selectList(ProjectPlanApprovalDO::getId, ids).stream()
                .collect(Collectors.toMap(ProjectPlanApprovalDO::getId, Function.identity()));
    }

    private <T> List<Long> ids(List<T> responses, Function<T, Long> field) {
        return responses.stream().filter(Objects::nonNull).map(field).filter(Objects::nonNull)
                .distinct().collect(Collectors.toList());
    }
}
