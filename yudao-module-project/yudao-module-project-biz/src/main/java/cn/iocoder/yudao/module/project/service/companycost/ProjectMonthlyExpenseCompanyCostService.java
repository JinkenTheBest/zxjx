package cn.iocoder.yudao.module.project.service.companycost;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.dal.dataobject.companycost.ProjectCompanyCostDO;
import cn.iocoder.yudao.module.project.dal.mysql.companycost.ProjectCompanyCostMapper;
import cn.iocoder.yudao.module.project.service.finance.ProjectMonthlyExpensePolicy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

/** 月费派生公司成本；调用方先持有月份守卫，并在同一事务记录完整结果审计。 */
@Service
@Slf4j
public class ProjectMonthlyExpenseCompanyCostService {
    private static final String NODE = "月费公司成本同步";
    @Resource private ProjectCompanyCostMapper mapper;

    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public Long sync(Long groupId, String expenseMonth, String expenseType, BigDecimal amount, Long operatorId) {
        try {
            ProjectMonthlyExpensePolicy.identity(groupId, NODE);
            ProjectMonthlyExpensePolicy.identity(operatorId, NODE);
            LocalDate occurDate = ProjectMonthlyExpensePolicy.month(expenseMonth, NODE).atDay(1);
            ProjectMonthlyExpensePolicy.type(expenseType, NODE);
            BigDecimal effectiveAmount = ProjectMonthlyExpensePolicy.effectiveAmount(amount, NODE);
            Long tenantId = TenantContextHolder.getRequiredTenantId();
            String costType = "manufacturing".equals(expenseType) ? "制造费用" : "五险一金";
            List<ProjectCompanyCostDO> current = mapper.selectMonthlyExpenseForUpdate(tenantId, groupId);
            if (current.size() > 1) throw invalidParamException(NODE + "失败：同一月费来源存在多条公司成本记录");
            if (!current.isEmpty()) {
                ProjectCompanyCostDO existing = current.get(0);
                if (!Objects.equals(existing.getOccurDate(), occurDate) || !Objects.equals(existing.getCostType(), costType))
                    throw invalidParamException(NODE + "失败：公司成本来源月份或费用类型与月费不一致");
                if (existing.getAmount().compareTo(effectiveAmount) != 0
                        && mapper.updateMonthlyExpenseAmount(tenantId, groupId, existing.getId(), effectiveAmount) != 1)
                    throw invalidParamException(NODE + "失败：有效金额修订未完成");
                log.info("月费公司成本同步完成：月费组编号={}，公司记录编号={}，有效金额={}", groupId, existing.getId(), effectiveAmount);
                return existing.getId();
            }
            if (effectiveAmount.signum() == 0) return null;
            ProjectCompanyCostDO record = new ProjectCompanyCostDO();
            record.setTenantId(tenantId);
            record.setOccurDate(occurDate);
            record.setCostType(costType);
            record.setAmount(effectiveAmount);
            record.setSourceType("MONTHLY_EXPENSE");
            record.setSourceId(groupId);
            record.setSourceDocumentId(groupId);
            record.setOperatorUserId(operatorId);
            if (mapper.insert(record) != 1 || record.getId() == null)
                throw invalidParamException(NODE + "失败：公司成本保存未完成");
            log.info("月费公司成本同步完成：月费组编号={}，公司记录编号={}，有效金额={}", groupId, record.getId(), effectiveAmount);
            return record.getId();
        } catch (ServiceException failure) {
            log.warn("月费公司成本同步失败：{}", failure.getMessage());
            if (failure.getMessage() != null && failure.getMessage().startsWith(NODE)) throw failure;
            throw invalidParamException(NODE + "失败：关联数据处理未完成，请核对后重试");
        } catch (RuntimeException failure) {
            log.error("月费公司成本同步失败：数据处理异常，月费事务将整体回滚", failure);
            throw invalidParamException(NODE + "失败：数据处理未完成，请稍后重试");
        }
    }
}
