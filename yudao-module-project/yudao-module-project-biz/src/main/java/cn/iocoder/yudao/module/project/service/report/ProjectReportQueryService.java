package cn.iocoder.yudao.module.project.service.report;

import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectReportQueryReqVO;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectReportQueryRespVO;

public interface ProjectReportQueryService {

    ProjectReportQueryRespVO queryReport(ProjectReportQueryReqVO reqVO);

}
