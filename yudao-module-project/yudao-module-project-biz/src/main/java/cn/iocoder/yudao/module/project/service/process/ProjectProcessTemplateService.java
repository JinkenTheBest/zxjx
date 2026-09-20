package cn.iocoder.yudao.module.project.service.process;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessTemplatePageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.process.vo.ProjectProcessTemplateSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTemplateDO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTemplateItemDO;

import javax.validation.Valid;
import java.util.List;

public interface ProjectProcessTemplateService {

    Long createProcessTemplate(@Valid ProjectProcessTemplateSaveReqVO createReqVO);

    void updateProcessTemplate(@Valid ProjectProcessTemplateSaveReqVO updateReqVO);

    void deleteProcessTemplate(Long id, Long operatorUserId, String reason);

    ProjectProcessTemplateDO validateProcessTemplate(Long id);

    ProjectProcessTemplateDO getProcessTemplate(Long id);

    List<ProjectProcessTemplateItemDO> getProcessTemplateItemList(Long templateId);

    PageResult<ProjectProcessTemplateDO> getProcessTemplatePage(ProjectProcessTemplatePageReqVO pageReqVO);

}
