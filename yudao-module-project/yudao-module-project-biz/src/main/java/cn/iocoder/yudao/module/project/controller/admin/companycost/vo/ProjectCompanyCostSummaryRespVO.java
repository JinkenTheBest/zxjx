package cn.iocoder.yudao.module.project.controller.admin.companycost.vo;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.Data;
import java.math.BigDecimal;
import java.util.List;

@Data
public class ProjectCompanyCostSummaryRespVO {
    @JsonSerialize(using = ToStringSerializer.class)
    private BigDecimal totalAmount;
    private Long totalCount;
    private List<Category> categories;

    @Data
    public static class Category {
        private String costType;
        @JsonSerialize(using = ToStringSerializer.class)
        private BigDecimal totalAmount;
        private Long totalCount;
    }
}
