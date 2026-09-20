package cn.iocoder.yudao.module.project.service.report;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectWorkReportPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectWorkReportSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.report.ProjectWorkReportDO;

import javax.validation.Valid;

public interface ProjectWorkReportService {

    Long createWorkReport(@Valid ProjectWorkReportSaveReqVO createReqVO);

    Long createMyWorkReport(Long loginUserId, Long loginDeptId, @Valid ProjectWorkReportSaveReqVO createReqVO);

    void updateMyWorkReport(Long loginUserId, Long loginDeptId, @Valid ProjectWorkReportSaveReqVO updateReqVO);

    PageResult<ProjectWorkReportDO> getWorkReportPage(ProjectWorkReportPageReqVO pageReqVO);

    ProjectWorkReportDO getWorkReport(Long id);

    PageResult<ProjectWorkReportDO> getMyWorkReportPage(Long loginUserId, ProjectWorkReportPageReqVO pageReqVO);

    ProjectWorkReportDO getMyWorkReport(Long loginUserId, Long id);

}
