package cn.iocoder.yudao.module.project.controller.admin.project.vo;

/** 已授权业务记录的项目显示字段；关联仍使用原始 projectId。 */
public interface ProjectNamedResponse {

    Long getProjectId();

    ProjectNamedResponse setProjectName(String projectName);
}
