package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderDO;
import cn.iocoder.yudao.module.project.dal.mysql.outsourcing.ProjectOutsourcingOrderMapper;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReconciliationContextDTO;
import cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.Resource;
import java.util.List;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.OUTSOURCING_ORDER_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.service.outsourcing.policy.ProjectOutsourcingReconciliationPolicy.DRAFTABLE_ORDER_STATUSES;

@Service
public class ProjectOutsourcingReconciliationContextService {

    @Resource
    private ProjectOutsourcingOrderMapper orderMapper;
    @Resource
    private ProjectResponseNameAssembler projectNames;
    @Resource
    private ProjectOutsourcingReconciliationReceiptSnapshotService receipts;

    public PageResult<ProjectOutsourcingReconciliationContextDTO.Order> getOrderOptions(
            Long projectId, String orderNo, PageParam page) {
        PageResult<ProjectOutsourcingOrderDO> candidates = orderMapper.selectReconciliationOrderOptions(
                projectId, orderNo, page, DRAFTABLE_ORDER_STATUSES);
        List<ProjectOutsourcingReconciliationContextDTO.Order> options = candidates.getList().stream()
                .map(this::summary).collect(Collectors.toList());
        PageResult<ProjectOutsourcingReconciliationContextDTO.Order> result = new PageResult<>(options,
                candidates.getTotal());
        projectNames.fill(result);
        return result;
    }

    @Transactional(readOnly = true)
    public ProjectOutsourcingReconciliationContextDTO getOrderContext(
            Long orderId, boolean includeOrderDetail, boolean includeReceiptDetail) {
        ProjectOutsourcingOrderDO order = orderMapper.selectVisibleReconciliationOrder(orderId);
        if (order == null || order.getProjectId() == null) {
            throw exception(OUTSOURCING_ORDER_NOT_EXISTS);
        }
        ProjectOutsourcingReconciliationContextDTO.Order response = summary(order);
        if (includeOrderDetail) {
            response.setVendorNameSnapshot(order.getVendorNameSnapshot())
                    .setProductNameSnapshot(order.getProductNameSnapshot())
                    .setProductQtySnapshot(order.getProductQtySnapshot())
                    .setProductUnitSnapshot(order.getProductUnitSnapshot())
                    .setPlannedStartDate(order.getPlannedStartDate())
                    .setPlannedEndDate(order.getPlannedEndDate());
        }
        projectNames.fill(response);
        ProjectOutsourcingReconciliationContextDTO context = new ProjectOutsourcingReconciliationContextDTO()
                .setOrder(response);
        if (includeReceiptDetail) {
            context.setReceipts(receipts.readVisible(order.getProjectId(), order.getId()));
        }
        return context;
    }

    private ProjectOutsourcingReconciliationContextDTO.Order summary(ProjectOutsourcingOrderDO order) {
        return new ProjectOutsourcingReconciliationContextDTO.Order().setId(order.getId())
                .setOrderNo(order.getOrderNo()).setProjectId(order.getProjectId()).setStatus(order.getStatus());
    }
}
