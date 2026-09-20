package cn.iocoder.yudao.module.project.service.print;

import cn.iocoder.yudao.module.project.controller.admin.print.vo.ProjectPrintPreviewRespVO;

public interface ProjectPrintRenderService {

    ProjectPrintPreviewRespVO preview(String objectCode, Long bizId);

}
