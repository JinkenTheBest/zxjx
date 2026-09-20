package cn.iocoder.yudao.module.project.controller.admin.trace.vo;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

import javax.validation.constraints.AssertTrue;
import javax.validation.constraints.Positive;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;

@Schema(description = "管理后台 - 项目质量追溯查询 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class ProjectQualityTraceReqVO extends PageParam {

    @Schema(description = "项目 ID", example = "1024")
    @Positive(message = "项目 ID 必须大于 0")
    private Long projectId;

    @Schema(description = "产品名称", example = "液压泵")
    @Size(min = 2, max = 200, message = "产品名称长度必须在 2 到 200 个字符之间")
    @Pattern(regexp = "^[^%_]*$", message = "产品名称不能包含 SQL 通配符")
    private String productName;

    @Schema(description = "验收批次号", example = "ACC-20260722-001")
    @Size(max = 64, message = "验收批次号不能超过 64 个字符")
    private String acceptanceNo;

    @Schema(description = "客户名称", example = "示例客户")
    @Size(min = 2, max = 200, message = "客户名称长度必须在 2 到 200 个字符之间")
    @Pattern(regexp = "^[^%_]*$", message = "客户名称不能包含 SQL 通配符")
    private String customerName;

    @Schema(description = "工序任务 ID", example = "2048")
    @Positive(message = "工序任务 ID 必须大于 0")
    private Long processTaskId;

    @AssertTrue(message = "至少填写一个质量追溯条件")
    @JsonIgnore
    public boolean isTraceConditionPresent() {
        return projectId != null || processTaskId != null || StrUtil.isNotBlank(productName)
                || StrUtil.isNotBlank(acceptanceNo) || StrUtil.isNotBlank(customerName);
    }

}
