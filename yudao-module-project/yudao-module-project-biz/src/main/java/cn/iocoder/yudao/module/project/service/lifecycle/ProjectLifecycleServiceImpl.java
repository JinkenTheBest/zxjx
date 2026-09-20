package cn.iocoder.yudao.module.project.service.lifecycle;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import cn.iocoder.yudao.module.project.enums.ProjectMainStatusEnum;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_STATUS_TRANSITION_INVALID;

@Service
@Validated
public class ProjectLifecycleServiceImpl implements ProjectLifecycleService {

    @Resource
    private ProjectBaseMapper projectBaseMapper;
    @Resource
    private ProjectLifecycleTransitionPolicy projectLifecycleTransitionPolicy;
    @Resource
    private ProjectOperationLogService projectOperationLogService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void transition(ProjectLifecycleTransitionReqDTO reqDTO) {
        transition(reqDTO, false);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void transitionForProcessFlow(ProjectLifecycleTransitionReqDTO reqDTO) {
        transition(reqDTO, true);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean completeExpiredWarranty(Long projectId, LocalDate asOfDate, Long operatorUserId) {
        if (projectId == null || asOfDate == null || operatorUserId == null) {
            throw new IllegalArgumentException("projectId、asOfDate 和 operatorUserId 不能为空");
        }
        ProjectBaseDO project = projectBaseMapper.selectByIdForUpdate(projectId);
        if (project == null) {
            throw exception(PROJECT_NOT_EXISTS);
        }
        if (!ProjectMainStatusEnum.WARRANTY.getStatus().equals(project.getStatus())
                || project.getWarrantyEndDate() == null
                || !project.getWarrantyEndDate().isBefore(asOfDate)) {
            return false;
        }
        transition(ProjectLifecycleTransitionReqDTO.builder()
                .projectId(projectId)
                .targetStatus(ProjectMainStatusEnum.COMPLETED.getStatus())
                .actionType("warranty_expired")
                .actionName("质保到期，项目完成")
                .reason("质保结束日期已过")
                .operatorUserId(operatorUserId)
                .remark("系统每日质保到期扫描")
                .build(), false);
        return true;
    }

    private void transition(ProjectLifecycleTransitionReqDTO reqDTO, boolean processFlow) {
        ProjectBaseDO project = processFlow
                ? projectBaseMapper.selectByIdForProcessFlowForUpdate(reqDTO.getProjectId())
                : projectBaseMapper.selectByIdForUpdate(reqDTO.getProjectId());
        if (project == null) {
            throw exception(PROJECT_NOT_EXISTS);
        }
        projectLifecycleTransitionPolicy.validate(project, reqDTO);
        String beforeStatus = project.getStatus();
        int updatedRows = processFlow
                ? projectBaseMapper.updateStatusForProcessFlow(project.getId(), reqDTO.getTargetStatus())
                : projectBaseMapper.updateById(ProjectBaseDO.builder()
                        .id(project.getId())
                        .status(reqDTO.getTargetStatus())
                        .build());
        if (updatedRows != 1) {
            throw exception(PROJECT_STATUS_TRANSITION_INVALID);
        }
        projectOperationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode(ProjectBizTypeConstants.PROJECT)
                .bizId(project.getId())
                .projectId(project.getId())
                .actionType(StrUtil.blankToDefault(reqDTO.getActionType(), reqDTO.getTargetStatus()))
                .actionName(StrUtil.blankToDefault(reqDTO.getActionName(), reqDTO.getTargetStatus()))
                .reason(reqDTO.getReason())
                .operatorUserId(reqDTO.getOperatorUserId())
                .operatorDeptId(reqDTO.getOperatorDeptId())
                .beforeSnapshot(snapshot(project, beforeStatus))
                .afterSnapshot(snapshot(project, reqDTO.getTargetStatus()))
                .remark(reqDTO.getRemark())
                .build());
    }

    private static Map<String, Object> snapshot(ProjectBaseDO project, String status) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", project.getId());
        snapshot.put("projectCode", project.getProjectCode());
        snapshot.put("projectName", project.getProjectName());
        snapshot.put("status", status);
        return snapshot;
    }

}
