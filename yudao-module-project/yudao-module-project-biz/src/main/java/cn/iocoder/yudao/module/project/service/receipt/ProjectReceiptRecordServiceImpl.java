package cn.iocoder.yudao.module.project.service.receipt;

import cn.hutool.core.util.ObjectUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.project.controller.admin.receipt.vo.ProjectReceiptRecordPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.receipt.vo.ProjectReceiptRecordSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.receipt.ProjectReceiptRecordDO;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.receipt.ProjectReceiptRecordMapper;
import cn.iocoder.yudao.module.project.enums.ProjectApprovalStatusEnum;
import cn.iocoder.yudao.module.project.service.config.ProjectCustomIndexService;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogCreateReqDTO;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogService;
import cn.iocoder.yudao.module.project.service.project.ProjectStatsService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.PROJECT_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.RECEIPT_RECORD_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.RECEIPT_RECORD_NO_DUPLICATE;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.RECEIPT_RECORD_STATUS_INVALID;

@Service
@Validated
public class ProjectReceiptRecordServiceImpl implements ProjectReceiptRecordService {

    private static final String OBJECT_CODE = "project_receipt_record";
    private static final int REASON_MAX_LENGTH = 500;

    @Resource
    private ProjectReceiptRecordMapper projectReceiptRecordMapper;
    @Resource
    private ProjectBaseMapper projectBaseMapper;
    @Resource
    private ProjectCustomIndexService projectCustomIndexService;
    @Resource
    private ProjectOperationLogService projectOperationLogService;
    @Resource
    private ProjectStatsService projectStatsService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createReceiptRecord(ProjectReceiptRecordSaveReqVO createReqVO) {
        validateProjectExistsForWrite(createReqVO.getProjectId());
        validateReceiptNoUnique(null, createReqVO.getReceiptNo());
        ProjectReceiptRecordDO receiptRecord = BeanUtils.toBean(createReqVO, ProjectReceiptRecordDO.class);
        receiptRecord.setApprovalStatus(ProjectApprovalStatusEnum.DRAFT.getStatus());
        int insertedRows = projectReceiptRecordMapper.insert(receiptRecord);
        if (insertedRows != 1) {
            throw persistenceWriteFailure("create receipt record", insertedRows, 1);
        }
        projectCustomIndexService.refreshIndex(OBJECT_CODE, receiptRecord.getId(), createReqVO.getCustomData());
        return receiptRecord.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateReceiptRecord(ProjectReceiptRecordSaveReqVO updateReqVO) {
        ProjectReceiptRecordDO dbReceiptRecord = validateReceiptRecordExistsForUpdate(updateReqVO.getId());
        validateProjectExistsForWrite(updateReqVO.getProjectId());
        validateDraft(dbReceiptRecord);
        validateReceiptNoUnique(updateReqVO.getId(), updateReqVO.getReceiptNo());
        ProjectReceiptRecordDO updateObj = BeanUtils.toBean(updateReqVO, ProjectReceiptRecordDO.class);
        updateObj.setApprovalStatus(dbReceiptRecord.getApprovalStatus());
        updateObj.setProcessInstanceId(dbReceiptRecord.getProcessInstanceId());
        int updatedRows = projectReceiptRecordMapper.updateById(updateObj);
        if (updatedRows != 1) {
            throw persistenceWriteFailure("update receipt record", updatedRows, 1);
        }
        projectCustomIndexService.refreshIndex(OBJECT_CODE, updateReqVO.getId(), updateReqVO.getCustomData());
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void confirmReceiptRecord(Long id, Long operatorUserId) {
        validateOperatorUserId(operatorUserId);
        ProjectReceiptRecordDO current = validateReceiptRecordExistsForUpdate(id);
        validateProjectExistsForWrite(current.getProjectId());
        // 重复确认不重复记账或产生审计记录；报表直接汇总已确认记录。
        if (ProjectApprovalStatusEnum.APPROVED.getStatus().equals(current.getApprovalStatus())) {
            return;
        }
        validateDraft(current);
        if (current.getReceiptAmount() == null || current.getReceiptAmount().signum() <= 0
                || current.getReceiptDate() == null) {
            throw invalidParamException("请先补齐回款日期和大于零的回款金额");
        }
        Map<String, Object> before = buildSnapshot(current);
        ProjectReceiptRecordDO update = new ProjectReceiptRecordDO();
        update.setId(id);
        update.setApprovalStatus(ProjectApprovalStatusEnum.APPROVED.getStatus());
        int updatedRows = projectReceiptRecordMapper.updateById(update);
        if (updatedRows != 1) {
            throw persistenceWriteFailure("confirm receipt record", updatedRows, 1);
        }
        current.setApprovalStatus(ProjectApprovalStatusEnum.APPROVED.getStatus());
        // 项目行锁串行化同项目确认，READ_COMMITTED 使汇总读取前一次已提交的回款。
        projectStatsService.recalculateProjectReceipt(current.getProjectId());
        projectOperationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode(OBJECT_CODE).bizId(id).projectId(current.getProjectId())
                .actionType("receipt_record_confirm").actionName("确认回款到账")
                .operatorUserId(operatorUserId).beforeSnapshot(before)
                .afterSnapshot(buildSnapshot(current)).build());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteReceiptRecord(Long id, Long operatorUserId, String reason) {
        validateOperatorUserId(operatorUserId);
        String normalizedReason = normalizeRequiredReason(reason);
        ProjectReceiptRecordDO dbReceiptRecord = validateReceiptRecordExistsForUpdate(id);
        validateDraft(dbReceiptRecord);
        int deletedRows = projectReceiptRecordMapper.deleteById(id);
        if (deletedRows != 1) {
            throw persistenceWriteFailure("delete receipt record", deletedRows, 1);
        }
        projectCustomIndexService.deleteIndex(OBJECT_CODE, id);
        projectOperationLogService.createOperationLog(ProjectOperationLogCreateReqDTO.builder()
                .objectCode(OBJECT_CODE)
                .bizId(id)
                .projectId(dbReceiptRecord.getProjectId())
                .actionType("receipt_record_delete")
                .actionName("删除回款记录草稿")
                .reason(normalizedReason)
                .operatorUserId(operatorUserId)
                .beforeSnapshot(buildSnapshot(dbReceiptRecord))
                .afterSnapshot(Collections.singletonMap("deleted", true))
                .build());
    }

    private void validateOperatorUserId(Long operatorUserId) {
        if (operatorUserId == null) {
            throw new IllegalArgumentException("operatorUserId cannot be null");
        }
    }

    private String normalizeRequiredReason(String reason) {
        String normalizedReason = trimUnicodeWhitespace(reason);
        if (normalizedReason == null || normalizedReason.isEmpty()) {
            throw new IllegalArgumentException("reason must not be blank");
        }
        if (normalizedReason.codePointCount(0, normalizedReason.length()) > REASON_MAX_LENGTH) {
            throw new IllegalArgumentException("reason cannot exceed 500 characters");
        }
        return normalizedReason;
    }

    private IllegalStateException persistenceWriteFailure(String operation, int actualRows, int expectedRows) {
        return new IllegalStateException("Persistence write failed: operation=" + operation
                + ", actualRows=" + actualRows + ", expectedRows=" + expectedRows);
    }

    private String trimUnicodeWhitespace(String value) {
        if (value == null) {
            return null;
        }
        int start = 0;
        int end = value.length();
        while (start < end) {
            int codePoint = value.codePointAt(start);
            if (!isUnicodeWhitespace(codePoint)) {
                break;
            }
            start += Character.charCount(codePoint);
        }
        while (start < end) {
            int codePoint = value.codePointBefore(end);
            if (!isUnicodeWhitespace(codePoint)) {
                break;
            }
            end -= Character.charCount(codePoint);
        }
        return value.substring(start, end);
    }

    private boolean isUnicodeWhitespace(int codePoint) {
        return Character.isWhitespace(codePoint) || Character.isSpaceChar(codePoint);
    }

    private Map<String, Object> buildSnapshot(ProjectReceiptRecordDO receiptRecord) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("id", receiptRecord.getId());
        snapshot.put("receiptNo", receiptRecord.getReceiptNo());
        snapshot.put("projectId", receiptRecord.getProjectId());
        snapshot.put("receiptAmount", receiptRecord.getReceiptAmount());
        snapshot.put("receiptDate", receiptRecord.getReceiptDate());
        snapshot.put("payerName", receiptRecord.getPayerName());
        snapshot.put("processInstanceId", receiptRecord.getProcessInstanceId());
        snapshot.put("approvalStatus", receiptRecord.getApprovalStatus());
        snapshot.put("remark", receiptRecord.getRemark());
        snapshot.put("customData", receiptRecord.getCustomData());
        return snapshot;
    }

    private ProjectReceiptRecordDO validateReceiptRecordExists(Long id) {
        ProjectReceiptRecordDO receiptRecord = projectReceiptRecordMapper.selectById(id);
        if (receiptRecord == null) {
            throw exception(RECEIPT_RECORD_NOT_EXISTS);
        }
        return receiptRecord;
    }

    private ProjectReceiptRecordDO validateReceiptRecordExistsForUpdate(Long id) {
        ProjectReceiptRecordDO receiptRecord = projectReceiptRecordMapper.selectByIdForUpdate(id);
        if (receiptRecord == null) {
            throw exception(RECEIPT_RECORD_NOT_EXISTS);
        }
        return receiptRecord;
    }

    private ProjectBaseDO validateProjectExistsForWrite(Long projectId) {
        ProjectBaseDO project = projectBaseMapper.selectByIdForUpdate(projectId);
        if (project == null) {
            throw exception(PROJECT_NOT_EXISTS);
        }
        return project;
    }

    private void validateDraft(ProjectReceiptRecordDO receiptRecord) {
        if (ObjectUtil.notEqual(ProjectApprovalStatusEnum.DRAFT.getStatus(), receiptRecord.getApprovalStatus())) {
            throw exception(RECEIPT_RECORD_STATUS_INVALID);
        }
    }

    private void validateReceiptNoUnique(Long id, String receiptNo) {
        ProjectReceiptRecordDO receiptRecord = projectReceiptRecordMapper.selectByReceiptNo(receiptNo);
        if (receiptRecord == null) {
            return;
        }
        if (id == null || ObjectUtil.notEqual(receiptRecord.getId(), id)) {
            throw exception(RECEIPT_RECORD_NO_DUPLICATE);
        }
    }

    @Override
    public ProjectReceiptRecordDO getReceiptRecord(Long id) {
        return projectReceiptRecordMapper.selectById(id);
    }

    @Override
    public ProjectReceiptRecordDO validateReceiptRecord(Long id) {
        return validateReceiptRecordExists(id);
    }

    @Override
    public PageResult<ProjectReceiptRecordDO> getReceiptRecordPage(ProjectReceiptRecordPageReqVO pageReqVO) {
        return projectReceiptRecordMapper.selectPage(pageReqVO);
    }

}
