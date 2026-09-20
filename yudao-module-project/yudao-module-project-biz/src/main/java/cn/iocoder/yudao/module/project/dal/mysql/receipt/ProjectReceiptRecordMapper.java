package cn.iocoder.yudao.module.project.dal.mysql.receipt;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.controller.admin.receipt.vo.ProjectReceiptRecordPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.receipt.ProjectReceiptRecordDO;
import cn.iocoder.yudao.module.project.enums.ProjectApprovalStatusEnum;
import org.apache.ibatis.annotations.Mapper;

import java.math.BigDecimal;
import java.util.List;

/**
 * Project receipt record mapper.
 */
@Mapper
public interface ProjectReceiptRecordMapper extends BaseMapperX<ProjectReceiptRecordDO> {

    default PageResult<ProjectReceiptRecordDO> selectPage(ProjectReceiptRecordPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ProjectReceiptRecordDO>()
                .likeIfPresent(ProjectReceiptRecordDO::getReceiptNo, reqVO.getReceiptNo())
                .eqIfPresent(ProjectReceiptRecordDO::getProjectId, reqVO.getProjectId())
                .betweenIfPresent(ProjectReceiptRecordDO::getReceiptDate, reqVO.getReceiptDate())
                .likeIfPresent(ProjectReceiptRecordDO::getPayerName, reqVO.getPayerName())
                .eqIfPresent(ProjectReceiptRecordDO::getApprovalStatus, reqVO.getApprovalStatus())
                .orderByDesc(ProjectReceiptRecordDO::getReceiptDate)
                .orderByDesc(ProjectReceiptRecordDO::getId));
    }

    default ProjectReceiptRecordDO selectByReceiptNo(String receiptNo) {
        return selectOne(ProjectReceiptRecordDO::getReceiptNo, receiptNo);
    }

    default ProjectReceiptRecordDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ProjectReceiptRecordDO::getId, id);
    }

    default List<ProjectReceiptRecordDO> selectListByProjectId(Long projectId) {
        return selectList(new LambdaQueryWrapperX<ProjectReceiptRecordDO>()
                .eq(ProjectReceiptRecordDO::getProjectId, projectId)
                .orderByDesc(ProjectReceiptRecordDO::getReceiptDate)
                .orderByDesc(ProjectReceiptRecordDO::getId));
    }

    default List<ProjectReceiptRecordDO> selectListForDashboardReceiptTrend(String approvalStatus) {
        return selectList(new LambdaQueryWrapperX<ProjectReceiptRecordDO>()
                .eq(ProjectReceiptRecordDO::getApprovalStatus, approvalStatus)
                .orderByAsc(ProjectReceiptRecordDO::getReceiptDate)
                .orderByAsc(ProjectReceiptRecordDO::getId));
    }

    default BigDecimal sumApprovedAmountByProjectId(Long projectId) {
        return selectListByProjectId(projectId).stream()
                .filter(receipt -> ProjectApprovalStatusEnum.APPROVED.getStatus().equals(receipt.getApprovalStatus()))
                .map(ProjectReceiptRecordDO::getReceiptAmount)
                .map(amount -> amount == null ? BigDecimal.ZERO : amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

}
