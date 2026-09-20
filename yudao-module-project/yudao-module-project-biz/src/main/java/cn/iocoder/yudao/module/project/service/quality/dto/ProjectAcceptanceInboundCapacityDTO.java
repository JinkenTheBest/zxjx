package cn.iocoder.yudao.module.project.service.quality.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Read model for the inbound capacity of one effective acceptance record.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectAcceptanceInboundCapacityDTO {

    private Long acceptanceRecordId;

    private String acceptanceNo;

    private String acceptanceType;

    private LocalDate acceptanceDate;

    private String status;

    private String result;

    private BigDecimal qualifiedQty;

    private BigDecimal inboundQty;

    private BigDecimal availableQty;

}
