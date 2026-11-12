package cn.iocoder.yudao.module.project.dal.mysql.material;

import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockBatchDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockLedgerDO;
import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import org.apache.ibatis.annotations.*;
import java.util.List;

/** 只供验收入库原单授权后的精确事实读取；历史软删行仍参与关联，不能隐藏坏批次。 */
@Mapper
public interface ProjectProductInboundDetailQueryMapper {
    @InterceptorIgnore(dataPermission="true")
    @Select("SELECT b.* FROM project_stock_batch b WHERE b.tenant_id=#{tenant} AND ("
            + "(b.source_type='product_inbound' AND (b.source_document_id=#{document} OR b.source_id IN (SELECT i.id FROM project_product_inbound_item i WHERE i.tenant_id=#{tenant} AND i.inbound_id=#{document})))"
            + " OR b.stock_ledger_id IN (SELECT l.id FROM project_stock_ledger l WHERE l.tenant_id=#{tenant} AND l.biz_type='product_inbound' AND l.biz_id=#{document})) ORDER BY b.id")
    List<ProjectStockBatchDO> selectBatches(@Param("tenant") Long tenant,@Param("document") Long document);

    @InterceptorIgnore(dataPermission="true")
    @Select("SELECT l.* FROM project_stock_ledger l WHERE l.tenant_id=#{tenant} AND ("
            + "(l.biz_type='product_inbound' AND l.biz_id=#{document}) OR l.id IN (SELECT b.stock_ledger_id FROM project_stock_batch b WHERE b.tenant_id=#{tenant} AND b.source_type='product_inbound' AND (b.source_document_id=#{document} OR b.source_id IN (SELECT i.id FROM project_product_inbound_item i WHERE i.tenant_id=#{tenant} AND i.inbound_id=#{document})))) ORDER BY l.id")
    List<ProjectStockLedgerDO> selectLedgers(@Param("tenant") Long tenant,@Param("document") Long document);
}
