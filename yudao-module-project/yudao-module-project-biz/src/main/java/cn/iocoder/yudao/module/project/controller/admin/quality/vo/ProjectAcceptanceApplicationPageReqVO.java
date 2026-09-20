package cn.iocoder.yudao.module.project.controller.admin.quality.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class ProjectAcceptanceApplicationPageReqVO extends PageParam {

    private String acceptanceNo;
    private Long projectId;
    private Long processTaskId;
    private String status;
    private String result;

}
