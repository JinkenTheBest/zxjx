package cn.iocoder.yudao.module.project.service.quality;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptancePageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptanceSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceRecordDO;

public interface ProjectAcceptanceService {

    Long createAcceptance(Long inspectorUserId, ProjectAcceptanceSaveReqVO createReqVO);

    boolean isAcceptanceEntryEligible(Long projectId);

    boolean isReinspectionEntryEligible(Long projectId, Long reworkId, Long sourceAcceptanceId);

    ProjectAcceptanceRecordDO getAcceptanceRecord(Long id);

    ProjectAcceptanceRecordDO validateAcceptanceRecord(Long id);

    PageResult<ProjectAcceptanceRecordDO> getAcceptanceRecordPage(ProjectAcceptancePageReqVO pageReqVO);

}
