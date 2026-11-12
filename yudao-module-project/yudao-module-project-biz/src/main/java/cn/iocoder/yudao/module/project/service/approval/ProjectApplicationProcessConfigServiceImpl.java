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
    public String getStockCostAdjustmentProcessKey() {
        ProjectObjectDefDO config = objectDefMapper.selectByObjectCode("project_stock_cost_adjustment");
        if (config == null || !Boolean.TRUE.equals(config.getEnableProcess())
                || !Integer.valueOf(0).equals(config.getStatus()) || StrUtil.isBlank(config.getDefaultProcessKey())) {
            throw new cn.iocoder.yudao.framework.common.exception.ServiceException(400,
                    "库存成本调整提交失败：独立审批流程尚未启用或配置，请完成配置后提交");
        }
        return config.getDefaultProcessKey();
    }
    @Override
    public String getInboundReversalProcessKey() {
        ProjectObjectDefDO config = objectDefMapper.selectByObjectCode("project_inbound_reversal");
        if (config == null || !Boolean.TRUE.equals(config.getEnableProcess())
                || !Integer.valueOf(0).equals(config.getStatus()) || StrUtil.isBlank(config.getDefaultProcessKey())) {
            throw new cn.iocoder.yudao.framework.common.exception.ServiceException(400,
                    "入库数量冲销失败：独立审批流程尚未启用或配置，请联系管理员配置后提交");
        }
        return config.getDefaultProcessKey();
    }

    @Override
    public boolean matchesInboundReversalProcessKey(String processDefinitionKey) {
        ProjectObjectDefDO config = objectDefMapper.selectByObjectCode("project_inbound_reversal");
        return config != null && Boolean.TRUE.equals(config.getEnableProcess())
                && Integer.valueOf(0).equals(config.getStatus()) && StrUtil.isNotBlank(config.getDefaultProcessKey())
                && StrUtil.equals(processDefinitionKey, config.getDefaultProcessKey());
    }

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

    /** 普通计划独立配置；采购继续使用既有绑定，不为普通计划回退到采购流程。 */
    @Override
    public String getGeneralPlanApprovalProcessKey() {
        return resolveProcessKey("project_general_plan_approval", null);
    }

    @Override
    public boolean isGeneralPlanConfigured() {
        ProjectObjectDefDO config = objectDefMapper.selectByObjectCode("project_general_plan_approval");
        return config != null && Boolean.TRUE.equals(config.getEnableProcess())
                && StrUtil.isNotBlank(config.getDefaultProcessKey());
    }

    @Override
    public java.util.List<String> getPlanApprovalProcessKeys() {
        java.util.List<String> keys = new java.util.ArrayList<>();
        keys.add(getPlanApprovalProcessKey());
        if (isGeneralPlanConfigured()) {
            String key = getGeneralPlanApprovalProcessKey();
            if (!keys.contains(key)) keys.add(key);
        }
        return keys;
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
                ProjectPlanApprovalServiceImpl.PROCESS_KEY)
                || matchesProcessKey(processDefinitionKey, "project_general_plan_approval", "project_general_plan_approval");
    }

    private String resolveProcessKey(String objectCode, String defaultProcessKey) {
        ProjectObjectDefDO objectDef = objectDefMapper.selectByObjectCode(objectCode);
        if (objectDef == null) {
            if (defaultProcessKey == null) throw exception(PROCESS_CONFIG_KEY_EMPTY);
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
