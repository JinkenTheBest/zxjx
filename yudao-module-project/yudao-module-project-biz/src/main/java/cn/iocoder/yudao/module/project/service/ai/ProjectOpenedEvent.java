package cn.iocoder.yudao.module.project.service.ai;

public class ProjectOpenedEvent {

    private final Long projectId;

    public ProjectOpenedEvent(Long projectId) {
        this.projectId = projectId;
    }

    public Long getProjectId() {
        return projectId;
    }

}
