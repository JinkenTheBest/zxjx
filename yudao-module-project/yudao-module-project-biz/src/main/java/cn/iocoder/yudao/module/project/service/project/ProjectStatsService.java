package cn.iocoder.yudao.module.project.service.project;

public interface ProjectStatsService {

    /** 同一事务刷新当前租户的受影响项目；调用方应在修改来源前按相同ID顺序锁定项目。 */
    void recalculateProjectCosts(java.util.Collection<Long> projectIds);

    void recalculateProjectCost(Long projectId);

    void recalculateProjectReceipt(Long projectId);

    void recalculateProjectProfit(Long projectId);

    void recalculateAll(Long projectId);

}
