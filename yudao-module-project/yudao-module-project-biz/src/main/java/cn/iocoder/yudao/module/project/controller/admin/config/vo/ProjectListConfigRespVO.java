package cn.iocoder.yudao.module.project.controller.admin.config.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - 动态列表配置 Response VO")
@Data
public class ProjectListConfigRespVO {

    @Schema(description = "业务对象")
    private ProjectFormConfigRespVO.ObjectInfo object;

    @Schema(description = "列表视图")
    private ViewInfo view;

    @Schema(description = "字段定义列表")
    private List<ProjectFormConfigRespVO.FieldInfo> fields;

    @Schema(description = "列表列配置")
    private List<ColumnInfo> columns;

    @Schema(description = "列表视图")
    @Data
    public static class ViewInfo {

        @Schema(description = "视图 ID", example = "50")
        private Long id;

        @Schema(description = "对象编码", example = "project")
        private String objectCode;

        @Schema(description = "视图编码", example = "project_default")
        private String viewCode;

        @Schema(description = "视图名称", example = "项目默认列表")
        private String viewName;

        @Schema(description = "场景", example = "default")
        private String scene;

        @Schema(description = "拥有者类型", example = "1")
        private Integer ownerType;

        @Schema(description = "拥有者 ID", example = "1001")
        private Long ownerId;

        @Schema(description = "是否默认视图", example = "true")
        private Boolean defaultFlag;

        @Schema(description = "筛选配置")
        private Map<String, Object> filterConfig;

        @Schema(description = "排序配置")
        private Map<String, Object> sortConfig;

        @Schema(description = "每页条数", example = "20")
        private Integer pageSize;

    }

    @Schema(description = "列表列配置")
    @Data
    public static class ColumnInfo {

        @Schema(description = "列 ID", example = "60")
        private Long id;

        @Schema(description = "视图 ID", example = "50")
        private Long viewId;

        @Schema(description = "字段编码", example = "projectName")
        private String fieldCode;

        @Schema(description = "列标题", example = "项目名称")
        private String title;

        @Schema(description = "列宽", example = "180")
        private Integer width;

        @Schema(description = "固定位置", example = "left")
        private String fixed;

        @Schema(description = "对齐方式", example = "left")
        private String align;

        @Schema(description = "是否显示", example = "true")
        private Boolean visible;

        @Schema(description = "是否可排序", example = "true")
        private Boolean sortable;

        @Schema(description = "是否汇总", example = "false")
        private Boolean summary;

        @Schema(description = "格式化配置")
        private Map<String, Object> formatConfig;

        @Schema(description = "排序", example = "1")
        private Integer sortNo;

    }

}
