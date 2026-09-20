package cn.iocoder.yudao.module.project.service.quality;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptanceSaveReqVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectReworkFinishReqVO;
import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectReworkPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceRecordDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectReworkRecordDO;

import java.math.BigDecimal;
import java.util.List;

public interface ProjectReworkService {

    Long createFromAcceptance(ProjectAcceptanceRecordDO acceptanceRecord, ProjectAcceptanceSaveReqVO reqVO);

    void finishRework(Long id, Long operatorUserId, ProjectReworkFinishReqVO reqVO);

    ProjectReworkRecordDO validateReinspectionSource(Long reworkId, Long projectId, Long sourceAcceptanceId);

    void completeReinspection(ProjectReworkRecordDO rework, ProjectAcceptanceRecordDO acceptanceRecord,
            BigDecimal remainingOutstanding, ProjectAcceptanceSaveReqVO reqVO);

    ProjectReworkRecordDO getReworkRecord(Long id);

    ProjectReworkRecordDO validateReworkRecord(Long id);

    PageResult<ProjectReworkRecordDO> getReworkRecordPage(ProjectReworkPageReqVO pageReqVO);

    List<ProjectReworkRecordDO> getPendingReinspectionOptions(Long projectId);

}
