package cn.iocoder.yudao.module.project.controller.admin.quality.vo;

import lombok.Data;

import javax.validation.constraints.NotNull;

@Data
public class ProjectAcceptanceApplicationSubmitReqVO {

    @NotNull(message = "验收申请不能为空")
    private Long id;

}
