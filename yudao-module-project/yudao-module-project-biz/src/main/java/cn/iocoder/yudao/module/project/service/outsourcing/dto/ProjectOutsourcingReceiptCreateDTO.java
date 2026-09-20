package cn.iocoder.yudao.module.project.service.outsourcing.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import javax.validation.Valid;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotEmpty;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectOutsourcingReceiptCreateDTO {

    @NotBlank
    @Size(max = 64)
    private String receiptNo;

    @NotNull
    private Long orderId;

    @NotBlank
    @Size(max = 100)
    private String requestId;

    @NotBlank
    @Size(max = 500)
    private String remark;

    @Valid
    @NotEmpty
    private List<ProjectOutsourcingReceiptItemDTO> items;

}
