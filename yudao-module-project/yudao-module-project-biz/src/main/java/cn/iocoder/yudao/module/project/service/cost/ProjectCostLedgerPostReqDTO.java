package cn.iocoder.yudao.module.project.service.cost;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectCostLedgerPostReqDTO {

    private String idempotencyKey;

    private Long projectId;

    private String sourceType;

    private Long sourceId;

    private Long sourceDocumentId;

    private Long personId;

    private String costType;

    private BigDecimal amount;

    private BigDecimal workHours;

    private LocalDate occurDate;

    private String remark;

    private Long reverseSourceId;

}
