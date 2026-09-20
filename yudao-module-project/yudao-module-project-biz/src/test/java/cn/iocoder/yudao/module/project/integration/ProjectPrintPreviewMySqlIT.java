package cn.iocoder.yudao.module.project.integration;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.project.controller.admin.print.vo.ProjectPrintPreviewRespVO;
import cn.iocoder.yudao.module.project.dal.dataobject.config.ProjectFieldDefDO;
import cn.iocoder.yudao.module.project.dal.dataobject.delivery.ProjectDeliverySignoffDO;
import cn.iocoder.yudao.module.project.dal.dataobject.dispatch.ProjectDispatchHistoryDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductInboundDO;
import cn.iocoder.yudao.module.project.dal.dataobject.material.ProjectProductOutboundDO;
import cn.iocoder.yudao.module.project.dal.dataobject.plan.ProjectPlanApprovalDO;
import cn.iocoder.yudao.module.project.dal.dataobject.print.ProjectPrintTemplateDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectAcceptanceRecordDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectReworkRecordDO;
import cn.iocoder.yudao.module.project.dal.mysql.config.ProjectFieldDefMapper;
import cn.iocoder.yudao.module.project.dal.mysql.delivery.ProjectDeliverySignoffMapper;
import cn.iocoder.yudao.module.project.dal.mysql.dispatch.ProjectDispatchHistoryMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductInboundMapper;
import cn.iocoder.yudao.module.project.dal.mysql.material.ProjectProductOutboundMapper;
import cn.iocoder.yudao.module.project.dal.mysql.plan.ProjectPlanApprovalMapper;
import cn.iocoder.yudao.module.project.dal.mysql.print.ProjectPrintTemplateMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectAcceptanceRecordMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectReworkRecordMapper;
import cn.iocoder.yudao.module.project.service.print.ProjectPrintFieldServiceImpl;
import cn.iocoder.yudao.module.project.service.print.ProjectPrintRenderService;
import cn.iocoder.yudao.module.project.service.print.ProjectPrintRenderServiceImpl;
import cn.iocoder.yudao.module.project.service.print.ProjectPrintTemplateService;
import cn.iocoder.yudao.module.project.service.print.ProjectPrintTemplateServiceImpl;
import cn.iocoder.yudao.module.project.service.print.adapter.ProjectPrintAcceptanceAdapter;
import cn.iocoder.yudao.module.project.service.print.adapter.ProjectPrintDeliverySignoffAdapter;
import cn.iocoder.yudao.module.project.service.print.adapter.ProjectPrintDispatchAdapter;
import cn.iocoder.yudao.module.project.service.print.adapter.ProjectPrintInboundAdapter;
import cn.iocoder.yudao.module.project.service.print.adapter.ProjectPrintOutboundAdapter;
import cn.iocoder.yudao.module.project.service.print.adapter.ProjectPrintPlanApprovalAdapter;
import cn.iocoder.yudao.module.project.service.print.adapter.ProjectPrintProjectAdapter;
import cn.iocoder.yudao.module.project.service.print.adapter.ProjectPrintReworkAdapter;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Import({ProjectPrintRenderServiceImpl.class, ProjectPrintFieldServiceImpl.class,
        ProjectPrintTemplateServiceImpl.class,
        ProjectPrintProjectAdapter.class, ProjectPrintDispatchAdapter.class,
        ProjectPrintAcceptanceAdapter.class, ProjectPrintReworkAdapter.class,
        ProjectPrintInboundAdapter.class, ProjectPrintOutboundAdapter.class,
        ProjectPrintDeliverySignoffAdapter.class, ProjectPrintPlanApprovalAdapter.class})
class ProjectPrintPreviewMySqlIT extends BaseDbUnitTest {

    private static final Long TEST_OPERATOR_USER_ID = 30L;

    @Resource
    private ProjectPrintRenderService projectPrintRenderService;
    @Resource
    private ProjectPrintTemplateService projectPrintTemplateService;
    @Resource
    private PlatformTransactionManager transactionManager;
    @Resource
    private ProjectPrintTemplateMapper projectPrintTemplateMapper;
    @Resource
    private ProjectFieldDefMapper projectFieldDefMapper;
    @Resource
    private ProjectBaseMapper projectBaseMapper;
    @Resource
    private ProjectDispatchHistoryMapper projectDispatchHistoryMapper;
    @Resource
    private ProjectAcceptanceRecordMapper projectAcceptanceRecordMapper;
    @Resource
    private ProjectReworkRecordMapper projectReworkRecordMapper;
    @Resource
    private ProjectProductInboundMapper projectProductInboundMapper;
    @Resource
    private ProjectProductOutboundMapper projectProductOutboundMapper;
    @Resource
    private ProjectDeliverySignoffMapper projectDeliverySignoffMapper;
    @Resource
    private ProjectPlanApprovalMapper projectPlanApprovalMapper;

    @Test
    void testEveryPrintTargetRendersLabelsAndRealDatabaseValues() {
        ProjectBaseDO project = ProjectBaseDO.builder()
                .projectCode("MYSQL-PRINT-PROJECT")
                .projectName("打印验证订单")
                .customData(singletonMap("serialNo", "SN-MYSQL-001"))
                .build();
        projectBaseMapper.insert(project);
        projectFieldDefMapper.insert(ProjectFieldDefDO.builder()
                .objectCode("project_base")
                .fieldCode("serialNo")
                .fieldName("自定义序列号")
                .fieldType("string")
                .status(0)
                .build());
        createTemplate("project_base", "projectNo", "项目编号", "custom.serialNo", "自定义序列号");
        ProjectPrintPreviewRespVO projectPreview = projectPrintRenderService.preview("project_base", project.getId());
        assertPreview(projectPreview, "projectNo", "项目编号", "MYSQL-PRINT-PROJECT");
        assertPreview(projectPreview, "custom.serialNo", "自定义序列号", "SN-MYSQL-001");

        ProjectDispatchHistoryDO dispatch = ProjectDispatchHistoryDO.builder()
                .projectId(project.getId())
                .processTaskId(101L)
                .actionType("dispatch")
                .operateTime(LocalDateTime.of(2026, 7, 15, 9, 0))
                .build();
        projectDispatchHistoryMapper.insert(dispatch);
        assertTarget("project_dispatch_history", dispatch.getId(), "actionType", "派工动作", "dispatch");

        ProjectAcceptanceRecordDO acceptance = ProjectAcceptanceRecordDO.builder()
                .acceptanceNo("MYSQL-PRINT-ACCEPT")
                .projectId(project.getId())
                .acceptanceType("initial")
                .status("qualified")
                .result("qualified")
                .acceptanceDate(LocalDate.of(2026, 7, 15))
                .batchQty(new BigDecimal("40.0000"))
                .qualifiedQty(new BigDecimal("40.0000"))
                .unqualifiedQty(BigDecimal.ZERO)
                .build();
        projectAcceptanceRecordMapper.insert(acceptance);
        assertTarget("project_acceptance_record", acceptance.getId(), "batchQty", "本批验收数量",
                new BigDecimal("40.0000"));

        ProjectReworkRecordDO rework = ProjectReworkRecordDO.builder()
                .reworkNo("MYSQL-PRINT-REWORK")
                .projectId(project.getId())
                .roundNo(1)
                .status("pending_recheck")
                .costAmount(new BigDecimal("12.00"))
                .build();
        projectReworkRecordMapper.insert(rework);
        assertTarget("project_rework_record", rework.getId(), "reworkNo", "返工单号",
                "MYSQL-PRINT-REWORK");

        ProjectProductInboundDO inbound = ProjectProductInboundDO.builder()
                .inboundNo("MYSQL-PRINT-IN")
                .projectId(project.getId())
                .inboundDate(LocalDate.of(2026, 7, 15))
                .warehouseCode("WH-01")
                .totalQty(new BigDecimal("40.0000"))
                .status("confirmed")
                .reversed(false)
                .build();
        projectProductInboundMapper.insert(inbound);
        assertTarget("project_product_inbound", inbound.getId(), "inboundNo", "入库单号",
                "MYSQL-PRINT-IN");

        ProjectProductOutboundDO outbound = ProjectProductOutboundDO.builder()
                .outboundNo("MYSQL-PRINT-OUT")
                .projectId(project.getId())
                .outboundDate(LocalDate.of(2026, 7, 15))
                .warehouseCode("WH-01")
                .totalQty(new BigDecimal("10.0000"))
                .status("confirmed")
                .reversed(false)
                .signoffStatus("pending")
                .build();
        projectProductOutboundMapper.insert(outbound);
        assertTarget("project_product_outbound", outbound.getId(), "signoffStatus", "签收状态", "pending");

        ProjectDeliverySignoffDO signoff = ProjectDeliverySignoffDO.builder()
                .signoffNo("MYSQL-PRINT-SIGN")
                .projectId(project.getId())
                .outboundId(outbound.getId())
                .status("signed")
                .build();
        projectDeliverySignoffMapper.insert(signoff);
        assertTarget("project_delivery_signoff", signoff.getId(), "signoffNo", "签收单号",
                "MYSQL-PRINT-SIGN");

        ProjectPlanApprovalDO plan = ProjectPlanApprovalDO.builder()
                .planNo("MYSQL-PRINT-PLAN")
                .projectId(project.getId())
                .planType("material")
                .status("approved")
                .build();
        projectPlanApprovalMapper.insert(plan);
        assertTarget("project_plan_approval", plan.getId(), "planType", "计划类型", "material");
    }

    @Test
    void testObjectLockSerializesConcurrentVersionActivation() throws Exception {
        String objectCode = "concurrency_object";
        ProjectPrintTemplateDO first = createInactiveTemplate(objectCode, "first");
        ProjectPrintTemplateDO second = createInactiveTemplate(objectCode, "second");
        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch firstLocked = new CountDownLatch(1);
        CountDownLatch secondStarted = new CountDownLatch(1);
        CountDownLatch releaseFirst = new CountDownLatch(1);
        try {
            Future<?> firstActivation = executor.submit(() -> transactionTemplate.execute(status -> {
                projectPrintTemplateMapper.selectListByObjectCodeForUpdate(objectCode);
                projectPrintTemplateMapper.deactivateByObjectCode(objectCode);
                projectPrintTemplateMapper.updateActiveFlag(first.getId(), true);
                firstLocked.countDown();
                await(releaseFirst);
                return null;
            }));
            assertTrue(firstLocked.await(5, TimeUnit.SECONDS));
            Future<?> secondActivation = executor.submit(() -> {
                secondStarted.countDown();
                projectPrintTemplateService.enableVersion(second.getId(), TEST_OPERATOR_USER_ID);
            });
            assertTrue(secondStarted.await(5, TimeUnit.SECONDS));
            assertThrows(TimeoutException.class, () -> secondActivation.get(300, TimeUnit.MILLISECONDS));

            releaseFirst.countDown();
            firstActivation.get(5, TimeUnit.SECONDS);
            secondActivation.get(5, TimeUnit.SECONDS);

            assertFalse(projectPrintTemplateMapper.selectById(first.getId()).getActiveFlag());
            assertTrue(projectPrintTemplateMapper.selectById(second.getId()).getActiveFlag());
            assertEquals(1, projectPrintTemplateMapper.selectListByObjectCodeForUpdate(objectCode).stream()
                    .filter(ProjectPrintTemplateDO::getActiveFlag)
                    .count());
        } finally {
            releaseFirst.countDown();
            executor.shutdownNow();
        }
    }

    private void assertTarget(String objectCode, Long bizId, String fieldCode, String label, Object expectedValue) {
        createTemplate(objectCode, fieldCode, label);
        assertPreview(projectPrintRenderService.preview(objectCode, bizId), fieldCode, label, expectedValue);
    }

    private void assertPreview(ProjectPrintPreviewRespVO preview, String fieldCode, String label,
            Object expectedValue) {
        assertEquals(label, preview.getLabels().get(fieldCode));
        assertEquals(expectedValue, preview.getFields().get(fieldCode));
        assertEquals(preview.getLabels().keySet(), preview.getFields().keySet());
    }

    private void createTemplate(String objectCode, String... fieldAndLabels) {
        Map<String, Object> fieldConfig = new LinkedHashMap<>();
        String[] fieldCodes = new String[fieldAndLabels.length / 2];
        Map<String, String> labels = new LinkedHashMap<>();
        for (int i = 0; i < fieldAndLabels.length; i += 2) {
            String fieldCode = fieldAndLabels[i];
            fieldCodes[i / 2] = fieldCode;
            labels.put(fieldCode, fieldAndLabels[i + 1]);
        }
        fieldConfig.put("fieldCodes", Arrays.asList(fieldCodes));
        fieldConfig.put("labels", labels);
        projectPrintTemplateMapper.insert(ProjectPrintTemplateDO.builder()
                .objectCode(objectCode)
                .templateCode(objectCode + "-default")
                .templateName(objectCode + " 默认模板")
                .documentType(objectCode)
                .version(1)
                .activeFlag(true)
                .fieldConfig(fieldConfig)
                .build());
    }

    private ProjectPrintTemplateDO createInactiveTemplate(String objectCode, String templateCode) {
        ProjectPrintTemplateDO template = ProjectPrintTemplateDO.builder()
                .objectCode(objectCode)
                .templateCode(templateCode)
                .templateName(templateCode)
                .documentType("concurrency")
                .version(1)
                .activeFlag(false)
                .build();
        projectPrintTemplateMapper.insert(template);
        return template;
    }

    private void await(CountDownLatch latch) {
        try {
            if (!latch.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Timed out waiting for concurrent activation checkpoint");
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for concurrent activation checkpoint", ex);
        }
    }

    private Map<String, Object> singletonMap(String key, Object value) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put(key, value);
        return result;
    }

}
