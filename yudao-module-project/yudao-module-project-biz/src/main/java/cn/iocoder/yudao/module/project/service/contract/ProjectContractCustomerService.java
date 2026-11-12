package cn.iocoder.yudao.module.project.service.contract;

import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.project.controller.admin.contract.vo.ProjectContractRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.customer.ProjectCustomerDO;
import cn.iocoder.yudao.module.project.dal.mysql.customer.ProjectCustomerMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.*;

/** 合同完成自身授权后，校验和展示同租户的选填客户。 */
@Service
@Slf4j
public class ProjectContractCustomerService {
    @Resource
    private ProjectCustomerMapper customerMapper;

    public void validateCustomer(Long customerId) {
        if (customerId == null) return;
        if (customerId <= 0) throw exception(CUSTOMER_PARAMETER_INVALID, "合同客户保存", "客户编号必须大于0");
        requireCustomer(customers(Collections.singletonList(customerId), "合同客户保存"), customerId, "合同客户保存");
    }

    public void fillNames(List<ProjectContractRespVO> contracts) {
        List<Long> ids = contracts.stream().filter(Objects::nonNull).map(ProjectContractRespVO::getCustomerId)
                .filter(Objects::nonNull).distinct().collect(Collectors.toList());
        if (ids.isEmpty()) return;
        Map<Long, ProjectCustomerDO> customers = customers(ids, "合同客户名称查询");
        for (ProjectContractRespVO contract : contracts) {
            if (contract != null && contract.getCustomerId() != null) {
                contract.setCustomerName(requireCustomer(customers, contract.getCustomerId(), "合同客户名称查询").getCustomerName());
            }
        }
    }

    private ProjectCustomerDO requireCustomer(Map<Long, ProjectCustomerDO> customers, Long id, String node) {
        ProjectCustomerDO customer = customers.get(id);
        if (customer == null) {
            log.warn("{}失败：客户不存在或不属于当前租户，客户编号={}", node, id);
            throw exception(CUSTOMER_NOT_EXISTS, node);
        }
        return customer;
    }

    private Map<Long, ProjectCustomerDO> customers(List<Long> ids, String node) {
        try {
            return customerMapper.selectList(new LambdaQueryWrapperX<ProjectCustomerDO>()
                    .eq(ProjectCustomerDO::getTenantId, TenantContextHolder.getRequiredTenantId())
                    .in(ProjectCustomerDO::getId, ids)).stream()
                    .collect(Collectors.toMap(ProjectCustomerDO::getId, customer -> customer));
        } catch (DataAccessException cause) {
            log.error("{}失败：客户档案读取异常", node, cause);
            throw exception(CUSTOMER_QUERY_FAILED, node);
        }
    }
}
