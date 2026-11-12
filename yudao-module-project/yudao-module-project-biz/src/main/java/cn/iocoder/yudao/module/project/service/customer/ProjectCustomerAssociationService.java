package cn.iocoder.yudao.module.project.service.customer;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.controller.admin.project.vo.ProjectBaseRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.customer.ProjectCustomerDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.customer.ProjectCustomerMapper;
import cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import javax.annotation.Resource;
import java.util.*;
import java.util.stream.Collectors;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserDeptId;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.*;

/** 项目已按原数据权限授权后，负责同租户客户关联与展示。 */
@Service
@Slf4j
public class ProjectCustomerAssociationService {
    @Resource private ProjectCustomerMapper customerMapper;
    @Resource private ProjectOperationLogService operationLogService;

    public ProjectCustomerDO requireCustomer(Long customerId) {
        if (customerId == null || customerId <= 0) {
            log.warn("项目客户关联失败：必须选择有效客户");
            throw exception(CUSTOMER_PARAMETER_INVALID, "项目客户关联", "必须选择有效客户");
        }
        ProjectCustomerDO customer = customers(Collections.singletonList(customerId)).get(customerId);
        if (customer == null) {
            log.warn("项目客户关联失败：客户不存在或不属于当前租户，客户编号={}", customerId);
            throw exception(CUSTOMER_NOT_EXISTS, "项目客户关联");
        }
        return customer;
    }

    public void fillNames(List<ProjectBaseRespVO> responses) {
        List<Long> ids = responses.stream().map(ProjectBaseRespVO::getCustomerId)
                .filter(Objects::nonNull).distinct().collect(Collectors.toList());
        Map<Long, ProjectCustomerDO> customers = customers(ids);
        for (ProjectBaseRespVO response : responses) {
            ProjectCustomerDO customer = customers.get(response.getCustomerId());
            if (response.getCustomerId() != null && customer == null) {
                log.error("项目客户名称查询失败：关联客户不存在，项目编号={}，客户编号={}", response.getId(), response.getCustomerId());
                throw exception(CUSTOMER_NOT_EXISTS, "项目客户名称查询");
            }
            response.setCustomerName(customer == null ? null : customer.getCustomerName());
        }
    }

    /** 仅装配已授权查询结果，不写回项目旧名称列。 */
    public void fillProjectNames(List<ProjectBaseDO> projects) {
        List<ProjectBaseRespVO> responses = projects.stream().map(project -> {
            ProjectBaseRespVO response = new ProjectBaseRespVO();
            response.setId(project.getId());
            response.setCustomerId(project.getCustomerId());
            return response;
        }).collect(Collectors.toList());
        fillNames(responses);
        for (int i = 0; i < projects.size(); i++) {
            projects.get(i).setCustomerName(responses.get(i).getCustomerName());
        }
    }

    /** 调用方持有项目锁并处于项目更新事务中，日志失败必须回滚改挂。 */
    public void recordChange(Long projectId, Long beforeId, ProjectCustomerDO after) {
        if (Objects.equals(beforeId, after.getId())) return;
        Long operatorId = getLoginUserId();
        if (operatorId == null) {
            log.warn("项目客户改挂失败：无法获取操作用户");
            throw exception(CUSTOMER_PARAMETER_INVALID, "项目客户改挂", "无法获取操作用户");
        }
        ProjectCustomerDO before = beforeId == null ? null : requireCustomer(beforeId);
        try {
            operationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                    .objectCode(ProjectBizTypeConstants.PROJECT).bizId(projectId).projectId(projectId)
                    .actionType("project_customer_change").actionName("项目客户改挂")
                    .operatorUserId(operatorId).operatorDeptId(getLoginUserDeptId())
                    .beforeSnapshot(snapshot(before)).afterSnapshot(snapshot(after)).build());
        } catch (RuntimeException ex) {
            log.error("项目客户改挂失败：操作记录写入失败，项目编号={}", projectId, ex);
            throw exception(CUSTOMER_SAVE_FAILED, "项目客户改挂操作记录");
        }
        log.info("项目客户改挂记录已写入：项目编号={}，原客户={}，新客户={}", projectId, beforeId, after.getId());
    }

    private Map<String, Object> snapshot(ProjectCustomerDO customer) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("customerId", customer == null ? null : customer.getId());
        values.put("customerName", customer == null ? null : customer.getCustomerName());
        return values;
    }

    private Map<Long, ProjectCustomerDO> customers(List<Long> ids) {
        if (ids.isEmpty()) return Collections.emptyMap();
        try {
            return customerMapper.selectList(new LambdaQueryWrapperX<ProjectCustomerDO>()
                    .eq(ProjectCustomerDO::getTenantId, TenantContextHolder.getRequiredTenantId())
                    .in(ProjectCustomerDO::getId, ids)).stream()
                    .collect(Collectors.toMap(ProjectCustomerDO::getId, customer -> customer));
        } catch (DataAccessException ex) {
            log.error("项目客户关联查询失败：客户档案读取异常", ex);
            throw exception(CUSTOMER_QUERY_FAILED, "项目客户关联查询");
        }
    }
}
