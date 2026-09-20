package cn.iocoder.yudao.module.project.service.config;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectListColumnDefPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectListColumnDefSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectListColumnDefDO;

import javax.validation.Valid;

public interface ProjectListColumnDefService {

    Long createListColumnDef(@Valid ProjectListColumnDefSaveReqVO createReqVO);

    void updateListColumnDef(@Valid ProjectListColumnDefSaveReqVO updateReqVO);

    void deleteListColumnDef(Long id, Long operatorUserId, String reason);

    ProjectListColumnDefDO getListColumnDef(Long id);

    PageResult<ProjectListColumnDefDO> getListColumnDefPage(ProjectListColumnDefPageReqVO pageReqVO);

}
