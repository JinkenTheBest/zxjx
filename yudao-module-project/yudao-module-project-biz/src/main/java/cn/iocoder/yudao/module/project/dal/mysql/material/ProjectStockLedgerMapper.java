package cn.iocoder.yudao.module.project.dal.mysql.material;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.project.controller.admin.ledger.vo.ProjectStockLedgerPageReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockLedgerDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import static cn.iocoder.yudao.module.project.enums.ProjectBizTypeConstants.PURCHASE_INBOUND;

import java.util.List;

/**
 * Project stock ledger mapper.
 */
@Mapper
public interface ProjectStockLedgerMapper extends BaseMapperX<ProjectStockLedgerDO> {

    default PageResult<ProjectStockLedgerDO> selectPage(ProjectStockLedgerPageReqVO reqVO) {
        return selectPageByWarehouse(reqVO, null, null);
    }

    default PageResult<ProjectStockLedgerDO> selectPageByWarehouse(ProjectStockLedgerPageReqVO reqVO, Long tenantId, String warehouseCode) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ProjectStockLedgerDO>()
                .eqIfPresent(ProjectStockLedgerDO::getTenantId, tenantId)
                .eqIfPresent(ProjectStockLedgerDO::getWarehouseCode, warehouseCode)
                .eqIfPresent(ProjectStockLedgerDO::getId, reqVO.getLedgerId())
                .eqIfPresent(ProjectStockLedgerDO::getMaterialId, reqVO.getMaterialId())
                .eqIfPresent(ProjectStockLedgerDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ProjectStockLedgerDO::getBizType, reqVO.getBizType())
                .eqIfPresent(ProjectStockLedgerDO::getBizId, reqVO.getBizId())
                .betweenIfPresent(ProjectStockLedgerDO::getCreateTime, reqVO.getCreateTime())
                .orderByDesc(ProjectStockLedgerDO::getCreateTime)
                .orderByDesc(ProjectStockLedgerDO::getId));
    }

    default List<ProjectStockLedgerDO> selectListByBiz(String bizType, Long bizId) {
        return selectList(new LambdaQueryWrapperX<ProjectStockLedgerDO>()
                .eq(ProjectStockLedgerDO::getBizType, bizType)
                .eq(ProjectStockLedgerDO::getBizId, bizId)
                .orderByDesc(ProjectStockLedgerDO::getId));
    }

    default List<ProjectStockLedgerDO> selectListByProjectId(Long projectId) {
        return selectList(new LambdaQueryWrapperX<ProjectStockLedgerDO>()
                .eq(ProjectStockLedgerDO::getProjectId, projectId)
                .orderByDesc(ProjectStockLedgerDO::getId));
    }

    default List<ProjectStockLedgerDO> selectListByMaterialId(Long materialId) {
        return selectList(new LambdaQueryWrapperX<ProjectStockLedgerDO>()
                .eq(ProjectStockLedgerDO::getMaterialId, materialId)
                .orderByDesc(ProjectStockLedgerDO::getId));
    }

    default ProjectStockLedgerDO selectByIdempotencyKey(String idempotencyKey) {
        return selectOne(ProjectStockLedgerDO::getIdempotencyKey, idempotencyKey);
    }

    /** 仅供已授权公司采购入库记账核对原业务事实；公开流水查询继续遵守项目范围。 */
    @InterceptorIgnore(dataPermission = "true")
    @Select("SELECT * FROM project_stock_ledger WHERE tenant_id=#{tenantId} AND idempotency_key=#{key}"
            + " AND biz_type='" + PURCHASE_INBOUND + "' AND project_id IS NULL"
            + " AND biz_id=#{bizId} AND biz_item_id=#{bizItemId} AND deleted=0")
    ProjectStockLedgerDO selectCompanyPurchasePostingFact(@Param("tenantId") Long tenantId, @Param("key") String key,
            @Param("bizId") Long bizId, @Param("bizItemId") Long bizItemId);

    default ProjectStockLedgerDO selectByIdempotencyKeyForUpdate(String idempotencyKey) {
        return selectOne(new LambdaQueryWrapperX<ProjectStockLedgerDO>()
                .eq(ProjectStockLedgerDO::getIdempotencyKey, idempotencyKey)
                .last("FOR UPDATE"));
    }

    default ProjectStockLedgerDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(ProjectStockLedgerDO::getId, id);
    }

    default ProjectStockLedgerDO selectByReverseSourceIdForUpdate(Long reverseSourceId) {
        return selectOne(new LambdaQueryWrapperX<ProjectStockLedgerDO>()
                .eq(ProjectStockLedgerDO::getReverseSourceId, reverseSourceId)
                .last("FOR UPDATE"));
    }

}
