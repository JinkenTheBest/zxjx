package cn.iocoder.yudao.module.project.service.outsourcing.dto;

import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingIssueDO;
import cn.iocoder.yudao.module.project.dal.dataobject.outsourcing.ProjectOutsourcingIssueItemDO;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectOutsourcingIssueDetailDTO {

    private ProjectOutsourcingIssueDO issue;
    private List<Item> items;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Item {
        private ProjectOutsourcingIssueItemDO item;
        private BigDecimal plannedQuantity;
        private BigDecimal cancelledQuantity;
        private BigDecimal confirmedNetQuantity;
        private BigDecimal remainingIssueQuantity;
    }
}
