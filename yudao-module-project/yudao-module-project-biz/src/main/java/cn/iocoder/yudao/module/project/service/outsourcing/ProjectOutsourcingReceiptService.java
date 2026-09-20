package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOrderDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingOutputCostAllocationDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReceiptConsumptionMappingDO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingActionDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReceiptCreateDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReceiptPageDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReceiptUpdateDTO;

import javax.validation.Valid;
import java.util.List;

public interface ProjectOutsourcingReceiptService {

    Long createReceipt(@Valid ProjectOutsourcingReceiptCreateDTO request, Long operatorUserId);

    void updateReceipt(@Valid ProjectOutsourcingReceiptUpdateDTO request, Long operatorUserId);

    void deleteReceipt(Long receiptId, @Valid ProjectOutsourcingActionDTO action, Long operatorUserId);

    void confirmReceipt(Long receiptId, @Valid ProjectOutsourcingActionDTO action, Long operatorUserId);

    void reverseReceipt(Long receiptId, @Valid ProjectOutsourcingActionDTO action, Long operatorUserId);

    ProjectOutsourcingReceiptDO getReceipt(Long id);

    List<ProjectOutsourcingReceiptItemDO> getReceiptItems(Long receiptId);

    ProjectOutsourcingOrderDO getReceiptOrder(Long receiptId);

    List<ProjectOutsourcingReceiptConsumptionMappingDO> getReceiptConsumptionMappings(Long receiptId);

    List<ProjectOutsourcingOutputCostAllocationDO> getReceiptOutputCostAllocations(Long receiptId);

    PageResult<ProjectOutsourcingReceiptDO> getReceiptPage(ProjectOutsourcingReceiptPageDTO request);

}
