package cn.iocoder.yudao.module.project.service.project;

public interface ProjectStatsService {

    void recalculateProjectCost(Long projectId);

    void recalculateProjectReceipt(Long projectId);

    void recalculateProjectProfit(Long projectId);

    void recalculateAll(Long projectId);

}
