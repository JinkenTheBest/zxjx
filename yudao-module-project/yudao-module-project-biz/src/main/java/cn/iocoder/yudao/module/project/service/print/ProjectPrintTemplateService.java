package cn.iocoder.yudao.module.project.service.print;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.print.vo.ProjectPrintTemplatePageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.print.vo.ProjectPrintTemplateSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.print.ProjectPrintTemplateDO;

import javax.validation.Valid;

public interface ProjectPrintTemplateService {

    Long createTemplate(@Valid ProjectPrintTemplateSaveReqVO reqVO);

    void updateTemplate(@Valid ProjectPrintTemplateSaveReqVO reqVO);

    default void enableVersion(Long id, Long operatorUserId) {
        enableVersion(id, operatorUserId, null);
    }

    void enableVersion(Long id, Long operatorUserId, String remark);

    ProjectPrintTemplateDO getTemplate(Long id);

    PageResult<ProjectPrintTemplateDO> getTemplatePage(ProjectPrintTemplatePageReqVO reqVO);

}
