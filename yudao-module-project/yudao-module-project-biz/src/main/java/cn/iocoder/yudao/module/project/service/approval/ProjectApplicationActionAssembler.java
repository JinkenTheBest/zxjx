package cn.iocoder.yudao.module.project.service.approval;

import cn.iocoder.yudao.module.project.controller.admin.cost.vo.ProjectCostApplyRespVO;
import cn.iocoder.yudao.module.project.controller.admin.material.vo.ProjectMaterialRequisitionRespVO;
import cn.iocoder.yudao.module.project.controller.admin.plan.vo.ProjectPlanApprovalRespVO;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 按服务端所有权和真实审批进度组装申请可用动作。 */
@Component
public class ProjectApplicationActionAssembler {

    @Resource
    private ProjectApplicationActionPolicy actionPolicy;
    @Resource
    private ProjectApplicationApprovalProgressService approvalProgressService;

    public ProjectCostApplyRespVO fillCost(Long loginUserId, ProjectCostApplyRespVO response) {
        if (response != null) {
            fillCosts(loginUserId, Collections.singletonList(response));
        }
        return response;
    }

    public List<ProjectCostApplyRespVO> fillCosts(Long loginUserId, List<ProjectCostApplyRespVO> responses) {
        Set<String> completed = completedProcessIds(responses, ProjectCostApplyRespVO::getProcessInstanceId);
        if (responses != null) {
            responses.stream().filter(Objects::nonNull).forEach(response -> response.setAvailableActions(
                    actionPolicy.availableActions(loginUserId, response.getCreator(), response.getApprovalStatus(),
                            response.getLatestFlag(), completed.contains(response.getProcessInstanceId()), true)));
        }
        return responses;
    }

    public ProjectMaterialRequisitionRespVO fillMaterial(Long loginUserId,
            ProjectMaterialRequisitionRespVO response) {
        if (response != null) {
            fillMaterials(loginUserId, Collections.singletonList(response));
        }
        return response;
    }

    public List<ProjectMaterialRequisitionRespVO> fillMaterials(Long loginUserId,
            List<ProjectMaterialRequisitionRespVO> responses) {
        Set<String> completed = completedProcessIds(responses,
                ProjectMaterialRequisitionRespVO::getProcessInstanceId);
        if (responses != null) {
            responses.stream().filter(Objects::nonNull).forEach(response -> response.setAvailableActions(
                    actionPolicy.availableActions(loginUserId, response.getCreator(), response.getApprovalStatus(),
                            response.getLatestFlag(), completed.contains(response.getProcessInstanceId()), false)));
        }
        return responses;
    }

    public ProjectPlanApprovalRespVO fillPlan(Long loginUserId, ProjectPlanApprovalRespVO response) {
        if (response != null) {
            fillPlans(loginUserId, Collections.singletonList(response));
        }
        return response;
    }

    public List<ProjectPlanApprovalRespVO> fillPlans(Long loginUserId, List<ProjectPlanApprovalRespVO> responses) {
        Set<String> completed = completedProcessIds(responses, ProjectPlanApprovalRespVO::getProcessInstanceId);
        if (responses != null) {
            responses.stream().filter(Objects::nonNull).forEach(response -> response.setAvailableActions(
                    actionPolicy.availableActions(loginUserId, response.getCreator(), response.getStatus(), true,
                            completed.contains(response.getProcessInstanceId()), false)));
        }
        return responses;
    }

    private <T> Set<String> completedProcessIds(List<T> responses, Function<T, String> processIdGetter) {
        if (responses == null || responses.isEmpty()) {
            return Collections.emptySet();
        }
        List<String> processInstanceIds = responses.stream().filter(Objects::nonNull).map(processIdGetter)
                .filter(Objects::nonNull).distinct().collect(Collectors.toList());
        return approvalProgressService.getProcessInstancesWithCompletedApprovalTask(processInstanceIds);
    }
}
