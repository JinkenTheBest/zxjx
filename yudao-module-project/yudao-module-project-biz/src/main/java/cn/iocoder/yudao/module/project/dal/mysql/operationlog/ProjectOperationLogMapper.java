package cn.iocoder.yudao.module.project.dal.mysql.operationlog;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.controller.admin.operationlog.vo.ProjectOperationLogPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.operationlog.ProjectOperationLogDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * Project operation log mapper.
 */
@Mapper
public interface ProjectOperationLogMapper extends BaseMapperX<ProjectOperationLogDO> {

    default PageResult<ProjectOperationLogDO> selectPage(ProjectOperationLogPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ProjectOperationLogDO>()
                .eq(ProjectOperationLogDO::getProjectId, reqVO.getProjectId())
                .eq(ProjectOperationLogDO::getObjectCode, reqVO.getObjectCode())
                .eq(ProjectOperationLogDO::getBizId, reqVO.getBizId())
                .orderByDesc(ProjectOperationLogDO::getOperateTime)
                .orderByDesc(ProjectOperationLogDO::getId));
    }

    default PageResult<ProjectOperationLogDO> selectCompanyRequisitionPage(Long requisitionId, PageParam pageParam) {
        return selectPage(pageParam, new LambdaQueryWrapperX<ProjectOperationLogDO>()
                .eq(ProjectOperationLogDO::getObjectCode, "project_material_requisition")
                .eq(ProjectOperationLogDO::getBizId, requisitionId)
                .isNull(ProjectOperationLogDO::getProjectId)
                .orderByDesc(ProjectOperationLogDO::getOperateTime)
                .orderByDesc(ProjectOperationLogDO::getId));
    }

    default PageResult<ProjectOperationLogDO> selectPlanPage(Long planId, PageParam pageParam) {
        return selectPage(pageParam, new LambdaQueryWrapperX<ProjectOperationLogDO>()
                .eq(ProjectOperationLogDO::getObjectCode, "project_plan_approval")
                .eq(ProjectOperationLogDO::getBizId, planId)
                .orderByDesc(ProjectOperationLogDO::getOperateTime)
                .orderByDesc(ProjectOperationLogDO::getId));
    }

    default PageResult<ProjectOperationLogDO> selectProjectPage(Long projectId, PageParam pageParam) {
        return selectPage(pageParam, new LambdaQueryWrapperX<ProjectOperationLogDO>()
                .eq(ProjectOperationLogDO::getProjectId, projectId)
                .ne(ProjectOperationLogDO::getObjectCode, "project_receipt_record")
                .orderByDesc(ProjectOperationLogDO::getOperateTime)
                .orderByDesc(ProjectOperationLogDO::getId));
    }

    default PageResult<ProjectOperationLogDO> selectContractPage(Long contractId, PageParam pageParam) {
        return selectPage(pageParam, new LambdaQueryWrapperX<ProjectOperationLogDO>()
                .eq(ProjectOperationLogDO::getObjectCode, "project_contract")
                .eq(ProjectOperationLogDO::getBizId, contractId)
                .isNull(ProjectOperationLogDO::getProjectId)
                .eq(ProjectOperationLogDO::getActionType, "contract_void")
                .orderByDesc(ProjectOperationLogDO::getOperateTime)
                .orderByDesc(ProjectOperationLogDO::getId));
    }

    default List<ProjectOperationLogDO> selectListByObjectCodeAndBizId(String objectCode, Long bizId) {
        return selectList(new LambdaQueryWrapperX<ProjectOperationLogDO>()
                .eq(ProjectOperationLogDO::getObjectCode, objectCode)
                .eq(ProjectOperationLogDO::getBizId, bizId)
                .orderByAsc(ProjectOperationLogDO::getOperateTime)
                .orderByAsc(ProjectOperationLogDO::getId));
    }
}
