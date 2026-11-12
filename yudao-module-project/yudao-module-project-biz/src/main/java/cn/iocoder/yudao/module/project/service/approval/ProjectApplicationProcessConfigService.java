package cn.iocoder.yudao.module.project.service.approval;

public interface ProjectApplicationProcessConfigService {

    String getStockCostAdjustmentProcessKey();

    String getInboundReversalProcessKey();

    boolean matchesInboundReversalProcessKey(String processDefinitionKey);

    String getCostApplyProcessKey();

    String getMaterialRequisitionProcessKey();

    String getPlanApprovalProcessKey();

    String getGeneralPlanApprovalProcessKey();

    boolean isGeneralPlanConfigured();

    java.util.List<String> getPlanApprovalProcessKeys();

    boolean matchesCostApplyProcessKey(String processDefinitionKey);

    boolean matchesMaterialRequisitionProcessKey(String processDefinitionKey);

    boolean matchesPlanApprovalProcessKey(String processDefinitionKey);

}
