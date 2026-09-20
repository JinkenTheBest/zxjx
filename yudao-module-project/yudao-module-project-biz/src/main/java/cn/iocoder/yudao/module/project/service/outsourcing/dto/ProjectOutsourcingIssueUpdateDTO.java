package cn.iocoder.yudao.module.project.service.outsourcing.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectOutsourcingIssueUpdateDTO {

    private Long id;

    private String requestId;

    private String remark;

    private List<ProjectOutsourcingIssueItemDTO> items;

}
