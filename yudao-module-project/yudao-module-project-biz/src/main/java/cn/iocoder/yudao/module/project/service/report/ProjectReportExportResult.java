package cn.iocoder.yudao.module.project.service.report;

import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectReportExportRowRespVO;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

@Data
@AllArgsConstructor
public class ProjectReportExportResult {

    private String filename;

    private String sheetName;

    private List<ProjectReportExportRowRespVO> rows;

}
