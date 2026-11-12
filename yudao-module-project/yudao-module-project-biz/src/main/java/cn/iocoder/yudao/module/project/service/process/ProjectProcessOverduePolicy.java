package cn.iocoder.yudao.module.project.service.process;

import cn.iocoder.yudao.module.project.enums.ProjectProcessStatusEnum;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

/** 按业务自然日计算；历史日期缺失时不伪造“未逾期”。 */
public final class ProjectProcessOverduePolicy {
    private ProjectProcessOverduePolicy() { }

    public static Long days(LocalDate plannedFinish, String status, LocalDateTime finishedAt, LocalDate today) {
        if (plannedFinish == null) return null;
        LocalDate end = today;
        if (ProjectProcessStatusEnum.FINISHED.getStatus().equals(status)) {
            if (finishedAt == null) return null;
            end = finishedAt.toLocalDate();
        }
        return Math.max(0L, ChronoUnit.DAYS.between(plannedFinish, end));
    }
}
