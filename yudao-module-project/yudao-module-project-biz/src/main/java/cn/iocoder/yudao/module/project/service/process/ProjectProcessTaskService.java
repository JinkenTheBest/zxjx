package cn.iocoder.yudao.module.project.service.process;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessTaskPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;

import java.util.List;

public interface ProjectProcessTaskService {

    void generateFromTemplate(Long projectId, Long templateId, Long operatorUserId);

    void assignProcessTask(Long id, Long ownerDeptId, Long ownerUserId, Long operatorUserId, String reason);

    void supplementProcessTask(Long id, Long ownerDeptId, Long ownerUserId, Long operatorUserId, String reason);

    void assignProcessTask(Long id, Long ownerDeptId, Long ownerUserId, Long operatorUserId, String reason,
            java.math.BigDecimal additionalLaborAmount, java.time.LocalDate feeDate, String requestId);

    void assignProcessTask(Long id, Long ownerDeptId, Long ownerUserId, Long operatorUserId, String reason,
            java.math.BigDecimal additionalLaborAmount, java.math.BigDecimal taxRate, java.time.LocalDate feeDate, String requestId);

    void supplementProcessTask(Long id, Long ownerDeptId, Long ownerUserId, Long operatorUserId, String reason,
            java.math.BigDecimal additionalLaborAmount, java.time.LocalDate feeDate, String requestId);

    void supplementProcessTask(Long id, Long ownerDeptId, Long ownerUserId, Long operatorUserId, String reason,
            java.math.BigDecimal additionalLaborAmount, java.math.BigDecimal taxRate, java.time.LocalDate feeDate, String requestId);

    void withdrawProcessTask(Long id, Long operatorUserId, String reason);

    void startProcessTask(Long id, Long operatorUserId);

    void pauseProcessTask(Long id, Long operatorUserId);

    void finishProcessTask(Long id, Long operatorUserId, List<String> attachmentUrls, String remark);

    void recalculateProjectProgress(Long projectId);

    PageResult<ProjectProcessTaskDO> getProcessTaskPage(ProjectProcessTaskPageReqVO pageReqVO);

    ProjectProcessTaskDO getProcessTask(Long id);

    PageResult<ProjectProcessTaskDO> getMyProcessTaskPage(Long ownerUserId, ProjectProcessTaskPageReqVO pageReqVO);

    ProjectProcessTaskDO getMyProcessTask(Long ownerUserId, Long id);

}
