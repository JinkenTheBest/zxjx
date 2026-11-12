package cn.iocoder.yudao.module.project.controller.admin.material.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import java.util.List;

@Data
@Schema(description = "管理后台 - 入库数量冲销详情与历次申请（按提交先后）")
public class ProjectInboundReversalDetailRespVO {
    private ProjectInboundReversalRespVO application;
    private List<ProjectInboundReversalRespVO> history;
}
