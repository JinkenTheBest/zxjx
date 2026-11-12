package cn.iocoder.yudao.module.project.service.companycost;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.companycost.vo.*;

public interface ProjectCompanyCostService {
    Long create(ProjectCompanyCostCreateReqVO req, Long userId, Long deptId);
    ProjectCompanyCostRespVO get(Long id);
    PageResult<ProjectCompanyCostRespVO> page(ProjectCompanyCostPageReqVO req);
    ProjectCompanyCostSummaryRespVO summary(ProjectCompanyCostPageReqVO req);
}
