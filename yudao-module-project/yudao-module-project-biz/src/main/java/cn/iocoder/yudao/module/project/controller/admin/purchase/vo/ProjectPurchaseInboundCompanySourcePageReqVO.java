package cn.iocoder.yudao.module.project.controller.admin.purchase.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import lombok.Data;
import lombok.EqualsAndHashCode;
import javax.validation.constraints.Size;

@Data
@EqualsAndHashCode(callSuper = true)
public class ProjectPurchaseInboundCompanySourcePageReqVO extends PageParam {
    @Size(max = 100, message = "公司采购入库来源查询：采购单号不能超过100字")
    private String planNo;
}
