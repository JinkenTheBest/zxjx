package cn.iocoder.yudao.module.project.service.approval;

public interface ProjectApplicationProcessConfigService {

    String getCostApplyProcessKey();

    String getMaterialRequisitionProcessKey();

    String getPlanApprovalProcessKey();

    boolean matchesCostApplyProcessKey(String processDefinitionKey);

    boolean matchesMaterialRequisitionProcessKey(String processDefinitionKey);

    boolean matchesPlanApprovalProcessKey(String processDefinitionKey);

}
