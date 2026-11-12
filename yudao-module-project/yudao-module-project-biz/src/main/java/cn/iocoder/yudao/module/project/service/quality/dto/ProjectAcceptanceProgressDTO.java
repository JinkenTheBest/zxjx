package cn.iocoder.yudao.module.project.service.quality.dto;

import lombok.Data;
import java.math.BigDecimal;

/** 本轮验收的实时关联进度，不替代申请历史状态或检验结果。 */
@Data
public class ProjectAcceptanceProgressDTO {
    private String inboundStatus;
    private BigDecimal qualifiedQty;
    private BigDecimal inboundQty;
    private String reworkStatus;
}
