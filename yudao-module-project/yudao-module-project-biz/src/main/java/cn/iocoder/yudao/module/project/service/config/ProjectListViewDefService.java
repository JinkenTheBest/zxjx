package cn.iocoder.yudao.module.project.service.config;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectListViewDefPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.config.vo.ProjectListViewDefSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectListViewDefDO;

import javax.validation.Valid;

public interface ProjectListViewDefService {

    Long createListViewDef(@Valid ProjectListViewDefSaveReqVO createReqVO);

    void updateListViewDef(@Valid ProjectListViewDefSaveReqVO updateReqVO);

    void deleteListViewDef(Long id, Long operatorUserId, String reason);

    ProjectListViewDefDO getListViewDef(Long id);

    PageResult<ProjectListViewDefDO> getListViewDefPage(ProjectListViewDefPageReqVO pageReqVO);

}
