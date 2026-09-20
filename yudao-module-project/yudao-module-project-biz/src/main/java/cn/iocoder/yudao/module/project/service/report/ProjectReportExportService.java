package cn.iocoder.yudao.module.project.service.report;

import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectReportExportReqVO;

public interface ProjectReportExportService {

    ProjectReportExportResult exportReport(ProjectReportExportReqVO reqVO);

}
