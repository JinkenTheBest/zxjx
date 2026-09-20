package cn.iocoder.yudao.module.project.service.ai;

public class ProjectApplicationSubmittedEvent {

    private final String bizType;
    private final Long bizId;

    public ProjectApplicationSubmittedEvent(String bizType, Long bizId) {
        this.bizType = bizType;
        this.bizId = bizId;
    }

    public String getBizType() {
        return bizType;
    }

    public Long getBizId() {
        return bizId;
    }

}
