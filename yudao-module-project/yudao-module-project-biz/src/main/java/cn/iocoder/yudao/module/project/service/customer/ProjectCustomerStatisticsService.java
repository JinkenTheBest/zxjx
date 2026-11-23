package cn.iocoder.yudao.module.project.service.customer;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.controller.admin.customer.vo.*;
import cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectBasePageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.service.project.ProjectProfitCalculator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import javax.annotation.Resource;
import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.CUSTOMER_QUERY_FAILED;

/** 客户经营查询，仅统计调用者当前可见且当前归属该客户的项目。 */
@Service
@Slf4j
public class ProjectCustomerStatisticsService {
    @Resource private ProjectBaseMapper projectMapper;
    @Resource private ProjectCustomerService customerService;

    public void fillStatistics(List<ProjectCustomerRespVO> customers) {
        if (customers.isEmpty()) return;
        Map<Long, ProjectCustomerRespVO> byId = customers.stream()
                .collect(Collectors.toMap(ProjectCustomerRespVO::getId, customer -> customer));
        List<ProjectBaseDO> projects;
        try {
            // 沿用 project_base 的租户及项目数据权限；不连接成本明细，避免一项目被重复计数。
            projects = projectMapper.selectList(new LambdaQueryWrapperX<ProjectBaseDO>()
                    .select(ProjectBaseDO::getId, ProjectBaseDO::getCustomerId,
                            ProjectBaseDO::getContractAmount, ProjectBaseDO::getNetAmount, ProjectBaseDO::getTotalCostAmount)
                    .in(ProjectBaseDO::getCustomerId, byId.keySet()));
        } catch (DataAccessException ex) {
            log.error("客户经营汇总查询失败：项目数据读取异常", ex);
            throw exception(CUSTOMER_QUERY_FAILED, "客户经营汇总查询");
        }
        customers.forEach(customer -> {
            customer.setProjectCount(0L);
            customer.setTotalCostAmount(BigDecimal.ZERO);
            customer.setProfitAmount(BigDecimal.ZERO);
        });
        for (ProjectBaseDO project : projects) {
            ProjectCustomerRespVO customer = byId.get(project.getCustomerId());
            BigDecimal cost = project.getTotalCostAmount() == null ? BigDecimal.ZERO : project.getTotalCostAmount();
            customer.setProjectCount(customer.getProjectCount() + 1);
            customer.setTotalCostAmount(customer.getTotalCostAmount().add(cost));
            customer.setProfitAmount(customer.getProfitAmount()
                    .add(ProjectProfitCalculator.amount(project.getEffectiveContractAmount(), cost)));
        }
    }

    public PageResult<ProjectCustomerProjectRespVO> getProjectPage(ProjectCustomerProjectPageReqVO request) {
        customerService.getCustomer(request.getCustomerId());
        ProjectBasePageReqVO query = new ProjectBasePageReqVO();
        query.setCustomerId(request.getCustomerId());
        query.setPageNo(request.getPageNo()); query.setPageSize(request.getPageSize());
        try {
            PageResult<ProjectBaseDO> page = projectMapper.selectPage(query);
            page.getList().forEach(ProjectProfitCalculator::refresh);
            return BeanUtils.toBean(page, ProjectCustomerProjectRespVO.class);
        } catch (DataAccessException ex) {
            log.error("客户项目查询失败：项目数据读取异常，客户编号={}", request.getCustomerId(), ex);
            throw exception(CUSTOMER_QUERY_FAILED, "客户项目查询");
        }
    }
}
