package cn.iocoder.yudao.module.project.controller.admin.plan;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.project.controller.admin.plan.vo.ProjectPlanApprovalPageReqVO;
import cn.iocoder.yudao.module.project.controller.admin.plan.vo.ProjectPlanApprovalRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanPurchaseItemDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanPurchaseItemMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationActionAssembler;
import cn.iocoder.yudao.module.project.service.approval.ProjectApplicationResponseAssembler;
import cn.iocoder.yudao.module.project.service.plan.ProjectPlanApprovalService;
import cn.iocoder.yudao.module.project.service.plan.ProjectPlanPurchaseItemService;
import cn.iocoder.yudao.module.project.service.project.ProjectResponseNameAssembler;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectPlanPurchaseOwnershipPageTest {

    @Test
    void testPurchasePagesDisplayOwnershipFromAuthorizedPurchaseLines() {
        ProjectPlanApprovalController projectPlanApprovalController = new ProjectPlanApprovalController();
        ProjectPlanApprovalService projectPlanApprovalService = mock(ProjectPlanApprovalService.class);
        ProjectPlanPurchaseItemMapper purchaseItemMapper = mock(ProjectPlanPurchaseItemMapper.class);
        ProjectBaseMapper projectBaseMapper = mock(ProjectBaseMapper.class);
        ProjectResponseNameAssembler projectAssembler = new ProjectResponseNameAssembler();
        ReflectionTestUtils.setField(projectAssembler, "projectBaseMapper", projectBaseMapper);
        ProjectApplicationResponseAssembler assembler = new ProjectApplicationResponseAssembler();
        ReflectionTestUtils.setField(assembler, "projectResponseNameAssembler", projectAssembler);
        ProjectPlanPurchaseItemService purchaseItems = new ProjectPlanPurchaseItemService();
        ReflectionTestUtils.setField(purchaseItems, "itemMapper", purchaseItemMapper);
        ReflectionTestUtils.setField(purchaseItems, "projectMapper", projectBaseMapper);
        ReflectionTestUtils.setField(projectPlanApprovalController, "projectPlanApprovalService", projectPlanApprovalService);
        ReflectionTestUtils.setField(projectPlanApprovalController, "applicationResponseAssembler", assembler);
        ReflectionTestUtils.setField(projectPlanApprovalController, "applicationActionAssembler", mock(ProjectApplicationActionAssembler.class));
        ReflectionTestUtils.setField(projectPlanApprovalController, "purchaseItemService", purchaseItems);

        ProjectPlanApprovalPageReqVO request = new ProjectPlanApprovalPageReqVO();
        List<ProjectPlanApprovalDO> plans = Arrays.asList(
                ProjectPlanApprovalDO.builder().id(1L).planType("purchase").build(),
                ProjectPlanApprovalDO.builder().id(2L).planType("purchase").build(),
                ProjectPlanApprovalDO.builder().id(3L).planType("采购").build(),
                ProjectPlanApprovalDO.builder().id(4L).planType("purchase").build(),
                ProjectPlanApprovalDO.builder().id(5L).planType("purchase").build(),
                ProjectPlanApprovalDO.builder().id(6L).planType("purchase").build(),
                ProjectPlanApprovalDO.builder().id(7L).planType("expense").build(),
                ProjectPlanApprovalDO.builder().id(8L).planType("purchase").build());
        PageResult<ProjectPlanApprovalDO> page = new PageResult<>(plans, 8L);
        when(projectPlanApprovalService.getMyPlanApprovalPage(request)).thenReturn(page);
        when(projectPlanApprovalService.getPlanApprovalPage(request)).thenReturn(page);
        List<Long> purchaseIds = Arrays.asList(1L, 2L, 3L, 4L, 5L, 6L, 8L);
        when(purchaseItemMapper.selectOwnershipByPlanIds(purchaseIds))
                .thenReturn(Arrays.asList(
                        purchaseLine(1L, "PROJECT", 20L), purchaseLine(1L, "PROJECT", 20L),
                        purchaseLine(2L, "COMPANY", null),
                        purchaseLine(3L, "PROJECT", 20L), purchaseLine(3L, "COMPANY", null),
                        purchaseLine(4L, "PROJECT", 20L), purchaseLine(4L, "PROJECT", 21L),
                        purchaseLine(5L, null, null),
                        purchaseLine(6L, "PROJECT", 21L)));
        when(projectBaseMapper.selectNamesByAuthorizedIds(Arrays.asList(20L, 21L)))
                .thenReturn(Collections.singletonList(ProjectBaseDO.builder().id(20L).projectName("制作项目").build()));

        for (PageResult<ProjectPlanApprovalRespVO> result : Arrays.asList(
                projectPlanApprovalController.getMyPlanApprovalPage(request).getData(),
                projectPlanApprovalController.getPlanApprovalPage(request).getData())) {
            List<String> labels = result.getList().stream().map(ProjectPlanApprovalRespVO::getPurchaseOwnershipLabel)
                    .collect(java.util.stream.Collectors.toList());
            assertEquals(Arrays.asList("制作项目", "公司采购", "公司与项目采购", "多项目采购",
                    "采购归属未记录", "项目名称不可用", null, "采购归属未记录"), labels);
            assertEquals(8L, result.getTotal());
        }
        verify(purchaseItemMapper, times(2)).selectOwnershipByPlanIds(purchaseIds);
    }

    private static ProjectPlanPurchaseItemDO purchaseLine(Long planId, String ownerType, Long projectId) {
        return ProjectPlanPurchaseItemDO.builder().planApprovalId(planId).ownerType(ownerType).projectId(projectId).build();
    }

}
