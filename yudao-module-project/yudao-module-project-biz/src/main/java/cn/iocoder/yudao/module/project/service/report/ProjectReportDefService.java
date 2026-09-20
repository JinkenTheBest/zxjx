package cn.iocoder.yudao.module.project.service.report;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectReportDefPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectReportDefRespVO;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectReportDefSaveReqVO;

import javax.validation.Valid;

public interface ProjectReportDefService {

    Long createReportDef(@Valid ProjectReportDefSaveReqVO createReqVO);

    void updateReportDef(@Valid ProjectReportDefSaveReqVO updateReqVO);

    PageResult<ProjectReportDefRespVO> getReportDefPage(ProjectReportDefPageReqVO pageReqVO);

}
