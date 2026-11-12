package cn.iocoder.yudao.module.project.service.labor;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.labor.vo.*;

public interface ProjectRepairLaborService {
    Long createLabor(ProjectRepairLaborCreateReqVO req, Long operatorUserId, Long operatorDeptId);
    ProjectRepairLaborSummaryRespVO getSummary(Long projectId);
    PageResult<ProjectRepairLaborRespVO> getPage(ProjectRepairLaborPageReqVO req);
}
