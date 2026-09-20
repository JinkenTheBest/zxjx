package cn.iocoder.yudao.module.project.job.warranty;

import cn.iocoder.yudao.framework.tenant.core.job.TenantJob;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.service.lifecycle.ProjectLifecycleService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService.SYSTEM_OPERATOR_USER_ID;

@Component
@Slf4j
public class ProjectWarrantyExpirationJob {

    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");

    @Resource
    private ProjectBaseMapper projectBaseMapper;
    @Resource
    private ProjectLifecycleService projectLifecycleService;

    @Scheduled(cron = "0 10 0 * * ?", zone = "Asia/Shanghai")
    @TenantJob
    public String completeExpiredWarrantyProjects() {
        LocalDate asOfDate = LocalDate.now(BUSINESS_ZONE);
        List<ProjectBaseDO> projects = projectBaseMapper.selectExpiredWarrantyProjects(asOfDate);
        int completedCount = 0;
        int skippedCount = 0;
        int failedCount = 0;
        for (ProjectBaseDO project : projects) {
            try {
                boolean completed = projectLifecycleService.completeExpiredWarranty(
                        project.getId(), asOfDate, SYSTEM_OPERATOR_USER_ID);
                if (completed) {
                    completedCount++;
                } else {
                    skippedCount++;
                }
            } catch (RuntimeException ex) {
                failedCount++;
                log.error("[completeExpiredWarrantyProjects][projectId={} 质保到期处理失败]", project.getId(), ex);
            }
        }
        String summary = String.format("质保到期扫描 selected=%s, completed=%s, skipped=%s, failed=%s",
                projects.size(), completedCount, skippedCount, failedCount);
        if (failedCount > 0) {
            throw new IllegalStateException(summary);
        }
        log.info("[completeExpiredWarrantyProjects][{}]", summary);
        return summary;
    }
}
