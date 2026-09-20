package cn.iocoder.yudao.module.project.controller.admin.config.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - 动态表单配置 Response VO")
@Data
public class ProjectFormConfigRespVO {

    @Schema(description = "业务对象")
    private ObjectInfo object;

    @Schema(description = "表单定义")
    private FormInfo form;

    @Schema(description = "字段定义列表")
    private List<FieldInfo> fields;

    @Schema(description = "表单分组列表")
    private List<GroupInfo> groups;

    @Schema(description = "表单字段布局列表")
    private List<FormFieldInfo> formFields;

    @Schema(description = "业务对象")
    @Data
    public static class ObjectInfo {

        @Schema(description = "对象 ID", example = "1")
        private Long id;

        @Schema(description = "对象编码", example = "project")
        private String objectCode;

        @Schema(description = "对象名称", example = "项目")
        private String objectName;

        @Schema(description = "物理表名", example = "project_base")
        private String tableName;

        @Schema(description = "对象类型", example = "1")
        private Integer objectType;

        @Schema(description = "是否启用流程", example = "true")
        private Boolean enableProcess;

        @Schema(description = "默认流程 Key", example = "project_approval")
        private String defaultProcessKey;

        @Schema(description = "状态", example = "0")
        private Integer status;

        @Schema(description = "备注")
        private String remark;

    }

    @Schema(description = "表单定义")
    @Data
    public static class FormInfo {

        @Schema(description = "表单 ID", example = "10")
        private Long id;

        @Schema(description = "对象编码", example = "project")
        private String objectCode;

        @Schema(description = "表单编码", example = "project_create")
        private String formCode;

        @Schema(description = "表单名称", example = "项目新增")
        private String formName;

        @Schema(description = "场景", example = "create")
        private String scene;

        @Schema(description = "版本", example = "2")
        private Integer version;

        @Schema(description = "是否启用", example = "true")
        private Boolean activeFlag;

        @Schema(description = "布局配置")
        private Map<String, Object> layoutConfig;

    }

    @Schema(description = "字段定义")
    @Data
    public static class FieldInfo {

        @Schema(description = "字段 ID", example = "20")
        private Long id;

        @Schema(description = "对象编码", example = "project")
        private String objectCode;

        @Schema(description = "字段编码", example = "projectName")
        private String fieldCode;

        @Schema(description = "字段名称", example = "项目名称")
        private String fieldName;

        @Schema(description = "字段类型", example = "text")
        private String fieldType;

        @Schema(description = "是否核心字段", example = "true")
        private Boolean coreFlag;

        @Schema(description = "物理列名", example = "project_name")
        private String physicalColumn;

        @Schema(description = "数据源类型", example = "1")
        private Integer dataSourceType;

        @Schema(description = "数据源配置")
        private Map<String, Object> dataSourceConfig;

        @Schema(description = "默认值")
        private String defaultValue;

        @Schema(description = "是否必填", example = "true")
        private Boolean required;

        @Schema(description = "是否唯一", example = "false")
        private Boolean uniqueFlag;

        @Schema(description = "是否只读", example = "false")
        private Boolean readonlyFlag;

        @Schema(description = "是否可搜索", example = "true")
        private Boolean searchable;

        @Schema(description = "是否可排序", example = "true")
        private Boolean sortable;

        @Schema(description = "是否可分组", example = "false")
        private Boolean groupable;

        @Schema(description = "是否可导出", example = "true")
        private Boolean exportable;

        @Schema(description = "公式表达式")
        private String formulaExpr;

        @Schema(description = "校验规则")
        private Map<String, Object> validateRule;

        @Schema(description = "扩展配置")
        private Map<String, Object> extraConfig;

        @Schema(description = "排序", example = "1")
        private Integer sortNo;

        @Schema(description = "状态", example = "0")
        private Integer status;

    }

    @Schema(description = "表单分组")
    @Data
    public static class GroupInfo {

        @Schema(description = "分组 ID", example = "30")
        private Long id;

        @Schema(description = "表单 ID", example = "10")
        private Long formId;

        @Schema(description = "分组编码", example = "base")
        private String groupCode;

        @Schema(description = "分组名称", example = "基础信息")
        private String groupName;

        @Schema(description = "图标")
        private String icon;

        @Schema(description = "是否可折叠", example = "true")
        private Boolean collapsible;

        @Schema(description = "是否默认展开", example = "true")
        private Boolean defaultExpand;

        @Schema(description = "显隐规则")
        private Map<String, Object> visibleRule;

        @Schema(description = "排序", example = "1")
        private Integer sortNo;

    }

    @Schema(description = "表单字段布局")
    @Data
    public static class FormFieldInfo {

        @Schema(description = "布局 ID", example = "40")
        private Long id;

        @Schema(description = "表单 ID", example = "10")
        private Long formId;

        @Schema(description = "分组 ID", example = "30")
        private Long groupId;

        @Schema(description = "字段编码", example = "projectName")
        private String fieldCode;

        @Schema(description = "组件类型", example = "input")
        private String componentType;

        @Schema(description = "标签", example = "项目名称")
        private String label;

        @Schema(description = "占位提示")
        private String placeholder;

        @Schema(description = "栅格跨度", example = "12")
        private Integer span;

        @Schema(description = "是否必填", example = "true")
        private Boolean required;

        @Schema(description = "是否只读", example = "false")
        private Boolean readonly;

        @Schema(description = "是否隐藏", example = "false")
        private Boolean hidden;

        @Schema(description = "显隐规则")
        private Map<String, Object> visibleRule;

        @Schema(description = "联动规则")
        private Map<String, Object> linkageRule;

        @Schema(description = "组件属性")
        private Map<String, Object> componentProps;

        @Schema(description = "排序", example = "1")
        private Integer sortNo;

    }

}
