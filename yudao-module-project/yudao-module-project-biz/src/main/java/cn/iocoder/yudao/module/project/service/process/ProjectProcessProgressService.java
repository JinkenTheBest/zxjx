package cn.iocoder.yudao.module.project.service.process;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * Recalculates project progress from process-task facts.
 */
@Service
public class ProjectProcessProgressService {

    private static final int PROGRESS_SCALE = 4;

    @Resource
    private ProjectProcessTaskMapper projectProcessTaskMapper;
    @Resource
    private ProjectBaseMapper projectBaseMapper;

    @Transactional(rollbackFor = Exception.class)
    public void recalculateProjectProgress(Long projectId) {
        List<ProjectProcessTaskDO> tasks = projectProcessTaskMapper.selectListByProjectIdForProgressCurrent(projectId);
        int updatedRows = projectBaseMapper.updateProgressForProcess(projectId, calculateProjectProgress(tasks));
        if (updatedRows != 1) {
            throw new IllegalStateException("Persistence write failed: operation=recalculate project progress"
                    + ", actualRows=" + updatedRows + ", expectedRows=1");
        }
    }

    private BigDecimal calculateProjectProgress(List<ProjectProcessTaskDO> tasks) {
        if (CollUtil.isEmpty(tasks)) {
            return BigDecimal.ZERO.setScale(PROGRESS_SCALE);
        }
        BigDecimal totalWeight = tasks.stream()
                .map(ProjectProcessTaskDO::getWeightPercent)
                .map(this::defaultDecimal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (totalWeight.compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal weightedProgress = tasks.stream()
                    .map(task -> defaultDecimal(task.getProgressPercent())
                            .multiply(defaultDecimal(task.getWeightPercent())))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            return weightedProgress.divide(totalWeight, PROGRESS_SCALE, RoundingMode.HALF_UP);
        }
        BigDecimal totalProgress = tasks.stream()
                .map(ProjectProcessTaskDO::getProgressPercent)
                .map(this::defaultDecimal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return totalProgress.divide(new BigDecimal(tasks.size()), PROGRESS_SCALE, RoundingMode.HALF_UP);
    }

    private BigDecimal defaultDecimal(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

}
