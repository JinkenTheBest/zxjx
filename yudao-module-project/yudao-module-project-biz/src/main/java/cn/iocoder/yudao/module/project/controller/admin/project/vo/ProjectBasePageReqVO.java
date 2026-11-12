package cn.iocoder.yudao.module.project.controller.admin.project.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.project.enums.ProjectTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Schema(description = "管理后台 - 项目档案分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ProjectBasePageReqVO extends PageParam {

    @Schema(description = "项目 ID", example = "1001")
    private Long id;

    @Schema(description = "项目编号或名称关键词", example = "维修")
    private String keyword;

    @Schema(description = "项目编号", example = "PJ-2026-001")
    private String projectCode;

    @Schema(description = "项目名称", example = "液压支架维修项目")
    private String projectName;

    @Schema(description = "项目类型", allowableValues = {"REPAIR", "PROCESS"})
    @InEnum(value = ProjectTypeEnum.class, message = "项目查询失败：项目类型必须是 {value}")
    private String projectType;

    @Schema(description = "客户名称", example = "山西某煤矿")
    private String customerName;

    private Long customerId;

    @Schema(description = "归集合同 ID", example = "3001")
    private Long contractId;

    @Schema(description = "项目负责人用户 ID", example = "1001")
    private Long ownerUserId;

    @Schema(description = "所属部门 ID", example = "2001")
    private Long ownerDeptId;

    @Schema(description = "项目状态", example = "draft")
    private String status;

}
