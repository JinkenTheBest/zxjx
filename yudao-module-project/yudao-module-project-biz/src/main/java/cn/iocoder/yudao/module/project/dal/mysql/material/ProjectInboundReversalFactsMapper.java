package cn.iocoder.yudao.module.project.dal.mysql.material;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import org.apache.ibatis.annotations.*;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockBatchConsumptionDO;
import java.util.List;

/** 原批次耗用事实含归档记录；物料锁已由来源核验持有，不允许以删记录或恢复余额重开冲销。 */
@Mapper @InterceptorIgnore(dataPermission = "true")
public interface ProjectInboundReversalFactsMapper {
    @Select("SELECT * FROM project_stock_batch_consumption WHERE tenant_id=#{tenantId} AND batch_id=#{batchId} FOR UPDATE")
    List<ProjectStockBatchConsumptionDO> lockConsumptions(@Param("tenantId") Long tenantId,@Param("batchId") Long batchId);
}
