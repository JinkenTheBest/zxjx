package cn.iocoder.yudao.module.project.service.trace;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.service.trace.dto.ProjectQualityTraceQueryDTO;
import cn.iocoder.yudao.module.project.service.trace.dto.ProjectQualityTraceResultDTO;

public interface ProjectQualityTraceService {

    PageResult<ProjectQualityTraceResultDTO> queryQualityTrace(ProjectQualityTraceQueryDTO query);

}
