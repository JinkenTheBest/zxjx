package cn.iocoder.yudao.module.project.service.approval;

public interface ProjectApplicationApprovalService {

    void approveCostApply(String processInstanceId, Long operatorUserId, String originalReason);

    void rejectCostApply(String processInstanceId, Long operatorUserId, String originalReason);

    void approveMaterialRequisition(String processInstanceId, Long operatorUserId, String originalReason);

    void rejectMaterialRequisition(String processInstanceId, Long operatorUserId, String originalReason);

}
