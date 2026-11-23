package cn.iocoder.yudao.module.project.service.report;

import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectReportExportReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectMaterialDO;
import java.util.function.BiPredicate;

public interface ProjectReportExportService {

    ProjectReportExportResult exportReport(ProjectReportExportReqVO reqVO);

    ProjectReportExportResult exportMaterialReport(ProjectReportExportReqVO reqVO,
            BiPredicate<ProjectBaseDO, ProjectMaterialDO> filter);

}
