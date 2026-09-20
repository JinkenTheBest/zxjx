package cn.iocoder.yudao.module.project.service.outsourcing.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectOutsourcingIssueItemDTO {

    private Long orderItemId;

    private BigDecimal quantity;

    private String sourceWarehouseCode;

}
