package cn.iocoder.yudao.module.project.service.receipt;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.receipt.vo.ProjectReceiptRecordPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.receipt.vo.ProjectReceiptRecordSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.receipt.ProjectReceiptRecordDO;

import javax.validation.Valid;

public interface ProjectReceiptRecordService {

    Long createReceiptRecord(@Valid ProjectReceiptRecordSaveReqVO createReqVO);

    void updateReceiptRecord(@Valid ProjectReceiptRecordSaveReqVO updateReqVO);

    void deleteReceiptRecord(Long id, Long operatorUserId, String reason);

    void confirmReceiptRecord(Long id, Long operatorUserId);

    ProjectReceiptRecordDO getReceiptRecord(Long id);

    ProjectReceiptRecordDO validateReceiptRecord(Long id);

    PageResult<ProjectReceiptRecordDO> getReceiptRecordPage(ProjectReceiptRecordPageReqVO pageReqVO);

}
