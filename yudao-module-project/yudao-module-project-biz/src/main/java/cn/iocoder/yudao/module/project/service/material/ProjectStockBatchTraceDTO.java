package cn.iocoder.yudao.module.project.service.material;

import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockBatchDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockBatchConsumptionDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectStockBatchPriceRevisionDO;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

/** 内部事实查询结果；耗用原价与批次当前有效价分别返回，不生成新的成本来源。 */
@Data
@AllArgsConstructor
public class ProjectStockBatchTraceDTO {
    private ProjectStockBatchDO batch;
    private List<ProjectStockBatchConsumptionDO> consumptions;
    private List<ProjectStockBatchPriceRevisionDO> priceRevisions;
}
