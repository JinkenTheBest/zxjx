package cn.iocoder.yudao.module.project.service.project;

import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceRecordDO;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceRecordMapper;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;
import java.util.Map;
import java.util.stream.Collectors;

/** 项目列表与驾驶舱共用的验收数量及进度口径。 */
@Component
public class ProjectAcceptanceProgressQuery {

    @Resource
    private ProjectAcceptanceRecordMapper projectAcceptanceRecordMapper;

    public Map<Long, BigDecimal> qualifiedQuantities(Collection<Long> projectIds) {
        return projectAcceptanceRecordMapper.selectEffectiveQualifiedQtyByProjectIds(projectIds).stream()
                .collect(Collectors.toMap(ProjectAcceptanceRecordDO::getProjectId,
                        record -> record.getQualifiedQty() == null ? BigDecimal.ZERO : record.getQualifiedQty()));
    }

    public BigDecimal calculate(Long projectId, BigDecimal productQty, BigDecimal qualifiedQty) {
        if (productQty == null || productQty.compareTo(BigDecimal.ZERO) <= 0
                || qualifiedQty == null || qualifiedQty.compareTo(BigDecimal.ZERO) < 0
                || qualifiedQty.compareTo(productQty) > 0) {
            throw new IllegalStateException("Invalid acceptance progress quantities for project " + projectId);
        }
        return qualifiedQty.multiply(new BigDecimal("100")).divide(productQty, 4, RoundingMode.HALF_UP);
    }
}