package cn.iocoder.yudao.module.project.service.cost;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.cost.vo.ProjectCostApplyChangeReqVO;
import cn.iocoder.yudao.module.project.controller.admin.cost.vo.ProjectCostApplyPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.cost.vo.ProjectCostApplySaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.cost.ProjectCostApplyDO;

import javax.validation.Valid;
import java.util.List;
import java.util.Map;

public interface ProjectCostApplyService {

    Long createCostApply(Long loginUserId, Long loginDeptId, @Valid ProjectCostApplySaveReqVO createReqVO);

    Long createMyCostApply(Long loginUserId, Long loginDeptId, @Valid ProjectCostApplySaveReqVO createReqVO);

    void updateCostApply(Long loginUserId, @Valid ProjectCostApplySaveReqVO updateReqVO);

    void deleteCostApply(Long operatorUserId, Long id);

    void withdrawCostApply(Long operatorUserId, Long id, String reason);

    void submitCostApply(Long userId, Long id, Map<String, List<Long>> startUserSelectAssignees);

    void submitMyCostApply(Long loginUserId, Long id, Map<String, List<Long>> startUserSelectAssignees);

    Long changeCostApply(Long userId, @Valid ProjectCostApplyChangeReqVO changeReqVO);

    ProjectCostApplyDO getCostApply(Long id);

    ProjectCostApplyDO getMyCostApply(Long loginUserId, Long id);

    ProjectCostApplyDO validateCostApply(Long id);

    List<ProjectCostApplyDO> getCostApplyVersionChain(Long id);

    List<ProjectCostApplyDO> getMyCostApplyVersionChain(Long loginUserId, Long id);

    PageResult<ProjectCostApplyDO> getCostApplyPage(ProjectCostApplyPageReqVO pageReqVO);

    PageResult<ProjectCostApplyDO> getMyCostApplyPage(Long loginUserId, ProjectCostApplyPageReqVO pageReqVO);

}
