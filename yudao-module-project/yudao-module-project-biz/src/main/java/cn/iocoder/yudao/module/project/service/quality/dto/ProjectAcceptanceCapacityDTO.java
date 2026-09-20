package cn.iocoder.yudao.module.project.service.quality.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * Read model for order-level acceptance capacity.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectAcceptanceCapacityDTO {

    private Long projectId;

    private BigDecimal productQty;

    private BigDecimal acceptedQty;

    private BigDecimal remainingQty;

    private String acceptanceStatus;

}
