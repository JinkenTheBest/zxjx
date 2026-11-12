package cn.iocoder.yudao.module.project.dal.mysql.purchase;

import cn.iocoder.yudao.module.project.dal.dataobject.purchase.ProjectPurchaseInboundItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanPurchaseItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.*;
import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import org.apache.ibatis.annotations.*;
import java.util.List;

/** 仅供采购详情在原单授权后读取本单事实；保留deleted以拒绝断裂，不锁读。 */
@Mapper
public interface ProjectPurchaseInboundDetailQueryMapper {
    @InterceptorIgnore(dataPermission="true")
    @Select("SELECT * FROM project_purchase_inbound_item WHERE tenant_id=#{tenant} AND inbound_id=#{document} ORDER BY id")
    List<ProjectPurchaseInboundItemDO> selectItems(@Param("tenant") Long tenant,@Param("document") Long document);

    @InterceptorIgnore(dataPermission="true")
    @Select("SELECT DISTINCT p.* FROM project_plan_purchase_item p JOIN project_purchase_inbound_item i ON i.plan_item_id=p.id AND i.tenant_id=p.tenant_id WHERE i.tenant_id=#{tenant} AND p.tenant_id=#{tenant} AND i.inbound_id=#{document} AND i.deleted=0")
    List<ProjectPlanPurchaseItemDO> selectSources(@Param("tenant") Long tenant,@Param("document") Long document);

    @InterceptorIgnore(dataPermission="true")
    @Select("SELECT DISTINCT m.* FROM project_material m JOIN project_purchase_inbound_item i ON i.material_id=m.id AND i.tenant_id=m.tenant_id WHERE i.tenant_id=#{tenant} AND m.tenant_id=#{tenant} AND i.inbound_id=#{document} AND i.deleted=0")
    List<ProjectMaterialDO> selectMaterials(@Param("tenant") Long tenant,@Param("document") Long document);

    // 原单、入库行、原流水三条稳定关联交叉查找；错误关联不能被其中单个过滤条件隐藏。
    @InterceptorIgnore(dataPermission="true")
    @Select("SELECT b.* FROM project_stock_batch b WHERE b.tenant_id=#{tenant} AND ("
            + "(b.source_type='project_purchase_inbound' AND (b.source_document_id=#{document} OR b.source_id IN (SELECT i.id FROM project_purchase_inbound_item i WHERE i.tenant_id=#{tenant} AND i.inbound_id=#{document})))"
            + " OR b.stock_ledger_id IN (SELECT l.id FROM project_stock_ledger l WHERE l.tenant_id=#{tenant} AND l.biz_type='project_purchase_inbound' AND l.biz_id=#{document})) ORDER BY b.id")
    List<ProjectStockBatchDO> selectBatches(@Param("tenant") Long tenant,@Param("document") Long document);

    @InterceptorIgnore(dataPermission="true")
    @Select("SELECT l.* FROM project_stock_ledger l WHERE l.tenant_id=#{tenant} AND ("
            + "(l.biz_type='project_purchase_inbound' AND l.biz_id=#{document}) OR l.id IN (SELECT b.stock_ledger_id FROM project_stock_batch b WHERE b.tenant_id=#{tenant} AND b.source_type='project_purchase_inbound' AND (b.source_document_id=#{document} OR b.source_id IN (SELECT i.id FROM project_purchase_inbound_item i WHERE i.tenant_id=#{tenant} AND i.inbound_id=#{document})))) ORDER BY l.id")
    List<ProjectStockLedgerDO> selectLedgers(@Param("tenant") Long tenant,@Param("document") Long document);
}
