package cn.iocoder.yudao.module.project.service.quality;

import cn.iocoder.yudao.module.project.controller.admin.quality.vo.ProjectAcceptanceApplicationCapacityRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceApplicationDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceRecordDO;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceApplicationMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceRecordMapper;
import cn.iocoder.yudao.module.project.enums.ProjectAcceptanceApplicationStatusEnum;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import javax.annotation.Resource;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashSet;
import java.util.Set;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

/** 只负责申请容量，不修改既有验收结果或入库容量口径。 */
@Service
@Slf4j
public class ProjectAcceptanceApplicationCapacityService {
    @Resource private ProjectBaseMapper projectMapper;
    @Resource private ProjectAcceptanceApplicationMapper applicationMapper;
    @Resource private ProjectAcceptanceRecordMapper recordMapper;

    @Transactional(readOnly = true)
    public ProjectAcceptanceApplicationCapacityRespVO getCapacity(Long projectId) {
        try { return queryCapacity(projectId); }
        catch (cn.iocoder.yudao.framework.common.exception.ServiceException failure) {
            log.warn("验收申请容量查询失败：{}", failure.getMessage());
            throw failure;
        } catch (RuntimeException failure) {
            log.error("验收申请容量查询失败：数据读取异常", failure);
            throw invalidParamException("验收申请容量查询失败：数据读取未完成，请稍后重试");
        }
    }

    private ProjectAcceptanceApplicationCapacityRespVO queryCapacity(Long projectId) {
        ProjectBaseDO project = projectId == null ? null : projectMapper.selectByIdForApplication(projectId);
        if (project == null) throw invalidParamException("验收申请容量查询失败：项目不存在或无权访问");
        BigDecimal total = validQuantity(project.getProductQty());
        BigDecimal applied = appliedQuantity(project.getId(), false);
        validateWithinTotal(total, applied);
        return ProjectAcceptanceApplicationCapacityRespVO.builder().projectId(projectId.toString())
                .projectType(project.getProjectType()).productQty(exact(total)).appliedQty(exact(applied))
                .remainingQty(exact(total.subtract(applied))).build();
    }

    /** 调用方已持有项目行锁；不得用快照查询替代此处当前读。 */
    public void validateAvailable(ProjectBaseDO project, BigDecimal requested) {
        BigDecimal total = validQuantity(project.getProductQty());
        BigDecimal applied = appliedQuantity(project.getId(), true);
        validateWithinTotal(total, applied);
        if (validQuantity(requested).compareTo(total.subtract(applied)) > 0) {
            log.warn("验收申请提交失败：项目编号={}，申请数量={}，剩余数量={}", project.getId(), requested, total.subtract(applied));
            throw invalidParamException("验收申请提交失败：本次数量超过剩余可申请数量 " + exact(total.subtract(applied)));
        }
    }

    private BigDecimal appliedQuantity(Long projectId, boolean currentRead) {
        BigDecimal applied = BigDecimal.ZERO;
        Set<Long> effectiveRecords = new HashSet<>();
        for (ProjectAcceptanceRecordDO record : recordMapper.selectInitialForApplicationCapacity(projectId, currentRead)) {
            applied = applied.add(validQuantity(record.getBatchQty()));
            effectiveRecords.add(record.getId());
        }
        for (ProjectAcceptanceApplicationDO application : applicationMapper.selectInitialForCapacity(projectId, currentRead)) {
            if (ProjectAcceptanceApplicationStatusEnum.DRAFT.getStatus().equals(application.getStatus())
                    || ProjectAcceptanceApplicationStatusEnum.CANCELED.getStatus().equals(application.getStatus())
                    || effectiveRecords.contains(application.getAcceptanceRecordId())) continue;
            applied = applied.add(validQuantity(application.getBatchQty()));
        }
        return applied;
    }

    private BigDecimal validQuantity(BigDecimal value) {
        if (value == null || value.signum() <= 0 || value.precision() - value.scale() > 14) {
            throw invalidParamException("验收申请容量校验失败：项目或批次数量无效");
        }
        try { return value.setScale(4, RoundingMode.UNNECESSARY); }
        catch (ArithmeticException failure) { throw invalidParamException("验收申请容量校验失败：数量最多保留四位小数"); }
    }
    private void validateWithinTotal(BigDecimal total, BigDecimal applied) {
        if (applied.compareTo(total) > 0) throw invalidParamException("验收申请容量查询失败：累计申请数量超过项目数量");
    }
    private String exact(BigDecimal value) { return value.setScale(4, RoundingMode.UNNECESSARY).toPlainString(); }
}
