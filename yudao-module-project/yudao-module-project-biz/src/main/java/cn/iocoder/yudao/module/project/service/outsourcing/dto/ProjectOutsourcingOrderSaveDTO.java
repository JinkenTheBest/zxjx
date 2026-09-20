package cn.iocoder.yudao.module.project.service.outsourcing.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectOutsourcingOrderSaveDTO {

    private Long id;

    private String orderNo;

    private Long projectId;

    private Long planApprovalId;

    private Long vendorId;

    private String orderType;

    private LocalDate plannedStartDate;

    private LocalDate plannedEndDate;

    private String remark;

    private List<ProjectOutsourcingOrderItemDTO> items;

}
