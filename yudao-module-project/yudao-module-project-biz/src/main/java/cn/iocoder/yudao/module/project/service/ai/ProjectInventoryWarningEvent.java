package cn.iocoder.yudao.module.project.service.ai;

public class ProjectInventoryWarningEvent {

    private final Long materialId;

    public ProjectInventoryWarningEvent(Long materialId) {
        this.materialId = materialId;
    }

    public Long getMaterialId() {
        return materialId;
    }

}
