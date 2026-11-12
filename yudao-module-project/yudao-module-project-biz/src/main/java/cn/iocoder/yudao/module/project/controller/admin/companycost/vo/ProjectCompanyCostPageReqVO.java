package cn.iocoder.yudao.module.project.controller.admin.companycost.vo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDate;

@Data
@EqualsAndHashCode(callSuper = true)
public class ProjectCompanyCostPageReqVO extends PageParam {
    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private LocalDate startDate;
    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private LocalDate endDate;
    private String costType;
    private String sourceType;
}
