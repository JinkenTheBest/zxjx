package cn.iocoder.yudao.module.project.service.report;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectListViewDefPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectListViewDefSaveReqVO;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectReportDefPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectReportDefRespVO;
import cn.iocoder.yudao.module.project.controller.admin.report.vo.ProjectReportDefSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectListViewDefDO;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectListViewDefMapper;
import cn.iocoder.yudao.module.project.service.config.ProjectListViewDefService;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.util.List;
import java.util.stream.Collectors;

@Service
@Validated
public class ProjectReportDefServiceImpl implements ProjectReportDefService {

    private static final String REPORT_SCENE = "report";

    @Resource
    private ProjectListViewDefService projectListViewDefService;
    @Resource
    private ProjectListViewDefMapper projectListViewDefMapper;

    @Override
    public Long createReportDef(ProjectReportDefSaveReqVO createReqVO) {
        ProjectReportReceiptClosure.requireAvailable(createReqVO.getReportCode());
        return projectListViewDefService.createListViewDef(toListViewSaveReqVO(createReqVO));
    }

    @Override
    public void updateReportDef(ProjectReportDefSaveReqVO updateReqVO) {
        ProjectReportReceiptClosure.requireAvailable(updateReqVO.getReportCode());
        projectListViewDefService.updateListViewDef(toListViewSaveReqVO(updateReqVO));
    }

    @Override
    public PageResult<ProjectReportDefRespVO> getReportDefPage(ProjectReportDefPageReqVO pageReqVO) {
        PageResult<ProjectListViewDefDO> pageResult =
                projectListViewDefMapper.selectPageExcludingNormalizedCodes(toListViewPageReqVO(pageReqVO),
                        ProjectReportReceiptClosure.CLOSED_REPORT_CODES);
        List<ProjectReportDefRespVO> list = pageResult.getList().stream()
                .map(this::toReportDefRespVO)
                .collect(Collectors.toList());
        return new PageResult<>(list, pageResult.getTotal());
    }

    private ProjectListViewDefSaveReqVO toListViewSaveReqVO(ProjectReportDefSaveReqVO reqVO) {
        return new ProjectListViewDefSaveReqVO()
                .setId(reqVO.getId())
                .setObjectCode(reqVO.getObjectCode())
                .setViewCode(reqVO.getReportCode())
                .setViewName(reqVO.getReportName())
                .setScene(REPORT_SCENE)
                .setOwnerType(reqVO.getOwnerType())
                .setOwnerId(reqVO.getOwnerId())
                .setDefaultFlag(reqVO.getDefaultFlag())
                .setFilterConfig(reqVO.getFilterConfig())
                .setSortConfig(reqVO.getSortConfig())
                .setPageSize(reqVO.getPageSize());
    }

    private ProjectListViewDefPageReqVO toListViewPageReqVO(ProjectReportDefPageReqVO reqVO) {
        ProjectListViewDefPageReqVO listReqVO = new ProjectListViewDefPageReqVO()
                .setObjectCode(reqVO.getObjectCode())
                .setViewCode(reqVO.getReportCode())
                .setViewName(reqVO.getReportName())
                .setScene(REPORT_SCENE)
                .setOwnerType(reqVO.getOwnerType())
                .setDefaultFlag(reqVO.getDefaultFlag());
        listReqVO.setPageNo(reqVO.getPageNo());
        listReqVO.setPageSize(reqVO.getPageSize());
        return listReqVO;
    }

    private ProjectReportDefRespVO toReportDefRespVO(ProjectListViewDefDO listViewDef) {
        return new ProjectReportDefRespVO()
                .setId(listViewDef.getId())
                .setObjectCode(listViewDef.getObjectCode())
                .setReportCode(listViewDef.getViewCode())
                .setReportName(listViewDef.getViewName())
                .setOwnerType(listViewDef.getOwnerType())
                .setOwnerId(listViewDef.getOwnerId())
                .setDefaultFlag(listViewDef.getDefaultFlag())
                .setFilterConfig(ProjectReportReceiptClosure.visibleConfig(listViewDef.getFilterConfig()))
                .setSortConfig(ProjectReportReceiptClosure.visibleConfig(listViewDef.getSortConfig()))
                .setPageSize(listViewDef.getPageSize());
    }

}
