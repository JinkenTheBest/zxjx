package cn.iocoder.yudao.module.project.service.approval;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectObjectDefDO;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectObjectDefMapper;
import cn.iocoder.yudao.module.project.service.cost.ProjectCostApplyServiceImpl;
import cn.iocoder.yudao.module.project.service.material.ProjectMaterialRequisitionServiceImpl;
import cn.iocoder.yudao.module.project.service.plan.ProjectPlanApprovalServiceImpl;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_CONFIG_DISABLED;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROCESS_CONFIG_KEY_EMPTY;

@Service
@Validated
public class ProjectApplicationProcessConfigServiceImpl implements ProjectApplicationProcessConfigService {

    @Resource
    private ProjectObjectDefMapper objectDefMapper;

    @Override
    public String getCostApplyProcessKey() {
        return resolveProcessKey(ProjectCostApplyServiceImpl.PROCESS_KEY, ProjectCostApplyServiceImpl.PROCESS_KEY);
    }

    @Override
    public String getMaterialRequisitionProcessKey() {
        return resolveProcessKey(ProjectMaterialRequisitionServiceImpl.PROCESS_KEY,
                ProjectMaterialRequisitionServiceImpl.PROCESS_KEY);
    }

    @Override
    public String getPlanApprovalProcessKey() {
        return resolveProcessKey(ProjectPlanApprovalServiceImpl.PROCESS_KEY, ProjectPlanApprovalServiceImpl.PROCESS_KEY);
    }

    @Override
    public boolean matchesCostApplyProcessKey(String processDefinitionKey) {
        return matchesProcessKey(processDefinitionKey, ProjectCostApplyServiceImpl.PROCESS_KEY,
                ProjectCostApplyServiceImpl.PROCESS_KEY);
    }

    @Override
    public boolean matchesMaterialRequisitionProcessKey(String processDefinitionKey) {
        return matchesProcessKey(processDefinitionKey, ProjectMaterialRequisitionServiceImpl.PROCESS_KEY,
                ProjectMaterialRequisitionServiceImpl.PROCESS_KEY);
    }

    @Override
    public boolean matchesPlanApprovalProcessKey(String processDefinitionKey) {
        return matchesProcessKey(processDefinitionKey, ProjectPlanApprovalServiceImpl.PROCESS_KEY,
                ProjectPlanApprovalServiceImpl.PROCESS_KEY);
    }

    private String resolveProcessKey(String objectCode, String defaultProcessKey) {
        ProjectObjectDefDO objectDef = objectDefMapper.selectByObjectCode(objectCode);
        if (objectDef == null) {
            return defaultProcessKey;
        }
        if (!Boolean.TRUE.equals(objectDef.getEnableProcess())) {
            throw exception(PROCESS_CONFIG_DISABLED);
        }
        if (StrUtil.isBlank(objectDef.getDefaultProcessKey())) {
            throw exception(PROCESS_CONFIG_KEY_EMPTY);
        }
        return objectDef.getDefaultProcessKey();
    }

    private boolean matchesProcessKey(String processDefinitionKey, String objectCode, String defaultProcessKey) {
        if (StrUtil.equals(processDefinitionKey, defaultProcessKey)) {
            return true;
        }
        ProjectObjectDefDO objectDef = objectDefMapper.selectByObjectCode(objectCode);
        return objectDef != null
                && Boolean.TRUE.equals(objectDef.getEnableProcess())
                && StrUtil.equals(processDefinitionKey, objectDef.getDefaultProcessKey());
    }

}
