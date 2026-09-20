package cn.iocoder.yudao.module.project.service.outsourcing;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationCancelSnapshotDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationChargeDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingReconciliationLossDO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingActionDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReconciliationCreateDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReconciliationDetailDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReconciliationPageDTO;
import cn.iocoder.yudao.module.project.service.outsourcing.dto.ProjectOutsourcingReconciliationUpdateDTO;

import javax.validation.Valid;
import java.util.List;

public interface ProjectOutsourcingReconciliationService {

    Long createReconciliation(@Valid ProjectOutsourcingReconciliationCreateDTO request, Long operatorUserId);

    void updateReconciliation(@Valid ProjectOutsourcingReconciliationUpdateDTO request, Long operatorUserId);

    void deleteReconciliation(Long reconciliationId, @Valid ProjectOutsourcingActionDTO action,
                              Long operatorUserId);

    void confirmReconciliation(Long reconciliationId, @Valid ProjectOutsourcingActionDTO action,
                               Long operatorUserId);

    void reverseReconciliation(Long reconciliationId, @Valid ProjectOutsourcingActionDTO action,
                               Long operatorUserId);

    ProjectOutsourcingReconciliationDO getReconciliation(Long id);

    ProjectOutsourcingReconciliationDetailDTO getReconciliationDetail(Long id);

    PageResult<ProjectOutsourcingReconciliationDO> getReconciliationPage(
            ProjectOutsourcingReconciliationPageDTO request);

    List<ProjectOutsourcingReconciliationChargeDO> getReconciliationCharges(Long reconciliationId);

    List<ProjectOutsourcingReconciliationLossDO> getReconciliationLosses(Long reconciliationId);

    List<ProjectOutsourcingReconciliationCancelSnapshotDO> getReconciliationCancelSnapshots(Long reconciliationId);

}
