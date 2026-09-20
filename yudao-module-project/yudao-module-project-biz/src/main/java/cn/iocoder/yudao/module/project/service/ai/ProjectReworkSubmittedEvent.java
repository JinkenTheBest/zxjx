package cn.iocoder.yudao.module.project.service.ai;

public class ProjectReworkSubmittedEvent {

    private final Long projectId;
    private final Long reworkId;

    public ProjectReworkSubmittedEvent(Long projectId, Long reworkId) {
        this.projectId = projectId;
        this.reworkId = reworkId;
    }

    public Long getProjectId() {
        return projectId;
    }

    public Long getReworkId() {
        return reworkId;
    }

}
