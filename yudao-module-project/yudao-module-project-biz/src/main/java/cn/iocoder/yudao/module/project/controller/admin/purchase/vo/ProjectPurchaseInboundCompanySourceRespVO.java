package cn.iocoder.yudao.module.project.controller.admin.purchase.vo;

import lombok.Data;

/** 入库选单只返回来源标识；不暴露采购审批内容、金额和其它项目明细。 */
@Data
public class ProjectPurchaseInboundCompanySourceRespVO {
    private Long id;
    private String planNo;
}
