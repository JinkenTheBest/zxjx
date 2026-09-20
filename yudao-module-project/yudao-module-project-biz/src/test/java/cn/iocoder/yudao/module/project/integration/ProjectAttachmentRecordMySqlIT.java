package cn.iocoder.yudao.module.project.integration;

import cn.hutool.core.io.FileUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import cn.iocoder.yudao.module.infra.api.file.FileApiImpl;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.infra.dal.mysql.file.FileMapper;
import cn.iocoder.yudao.module.infra.framework.file.core.client.local.LocalFileClient;
import cn.iocoder.yudao.module.infra.framework.file.core.client.local.LocalFileClientConfig;
import cn.iocoder.yudao.module.infra.service.file.FileConfigService;
import cn.iocoder.yudao.module.infra.service.file.FileServiceImpl;
import cn.iocoder.yudao.module.project.controller.admin.attachment.vo.ProjectAttachmentRecordSaveReqVO;
import cn.iocoder.yudao.module.project.dal.dataobject.attachment.ProjectAttachmentRecordDO;
import cn.iocoder.yudao.module.project.dal.dataobject.operationlog.ProjectOperationLogDO;
import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.mysql.attachment.ProjectAttachmentRecordMapper;
import cn.iocoder.yudao.module.project.dal.mysql.operationlog.ProjectOperationLogMapper;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.service.attachment.ProjectAttachmentRecordService;
import cn.iocoder.yudao.module.project.service.attachment.ProjectAttachmentRecordServiceImpl;
import cn.iocoder.yudao.module.project.service.attachment.adapter.ProjectAttachmentProjectAdapter;
import cn.iocoder.yudao.module.project.service.operationlog.ProjectOperationLogServiceImpl;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import org.mybatis.spring.annotation.MapperScan;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.validation.beanvalidation.MethodValidationPostProcessor;

import javax.annotation.Resource;
import javax.validation.ConstraintViolationException;
import javax.sql.DataSource;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ATTACHMENT_BIZ_RECORD_NOT_EXISTS;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ATTACHMENT_FILE_INVALID;
import static cn.iocoder.yudao.module.project.enums.ErrorCodeConstants.ATTACHMENT_RECORD_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@Import({FileApiImpl.class, FileServiceImpl.class,
        ProjectAttachmentRecordServiceImpl.class, ProjectAttachmentProjectAdapter.class,
        ProjectOperationLogServiceImpl.class, ProjectAttachmentRecordMySqlIT.TenantSqlTestConfiguration.class})
@MapperScan(basePackageClasses = FileMapper.class)
class ProjectAttachmentRecordMySqlIT extends BaseDbUnitTest {

    private static final Long TENANT_ONE = 1L;
    private static final Long TENANT_TWO = 2L;

    @Resource
    private FileApi fileApi;
    @Resource
    private FileMapper fileMapper;
    @Resource
    private ProjectAttachmentRecordService attachmentService;
    @Resource
    private ProjectAttachmentRecordMapper attachmentMapper;
    @Resource
    private ProjectBaseMapper projectBaseMapper;
    @Resource
    private ProjectOperationLogMapper operationLogMapper;
    @Resource
    private DataSource dataSource;
    @Resource
    private MybatisPlusInterceptor mybatisPlusInterceptor;
    @Resource
    private TenantLineInnerInterceptor tenantLineInnerInterceptor;

    @MockBean
    private FileConfigService fileConfigService;

    private LocalFileClient localFileClient;
    private String localBasePath;
    private Long createdInfraFileId;

    @TestConfiguration(proxyBeanMethods = false)
    static class TenantSqlTestConfiguration {

        @Bean
        static MethodValidationPostProcessor methodValidationPostProcessor() {
            return new MethodValidationPostProcessor();
        }

        @Bean
        TenantLineInnerInterceptor tenantLineInnerInterceptor(MybatisPlusInterceptor interceptor) {
            TenantLineInnerInterceptor inner = new TenantLineInnerInterceptor(
                    new TenantDatabaseInterceptor(new TenantProperties()));
            MyBatisUtils.addInterceptor(interceptor, inner, 0);
            return inner;
        }
    }

    @BeforeEach
    void setUpRealLocalFileClient() {
        localBasePath = "target/attachment-it-files-" + UUID.randomUUID().toString().replace("-", "");
        localFileClient = new LocalFileClient(9001L, new LocalFileClientConfig()
                .setBasePath(localBasePath)
                .setDomain("https://files.local"));
        localFileClient.init();
        when(fileConfigService.getMasterFileClient()).thenReturn(localFileClient);
    }

    @AfterEach
    void cleanContextAndFiles() {
        if (createdInfraFileId != null) {
            JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
            jdbcTemplate.update("DELETE FROM infra_file WHERE id = ?", createdInfraFileId);
            Long remaining = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM infra_file WHERE id = ?",
                    Long.class, createdInfraFileId);
            assertEquals(0L, remaining);
        }
        TenantContextHolder.clear();
        FileUtil.del(localBasePath);
    }

    @Test
    void testTenantSqlInterceptorConfiguration() {
        assertTrue(mybatisPlusInterceptor.getInterceptors().get(0) instanceof TenantLineInnerInterceptor);
        TenantLineInnerInterceptor inner =
                (TenantLineInnerInterceptor) mybatisPlusInterceptor.getInterceptors().get(0);
        assertFalse(inner.getTenantLineHandler().ignoreTable("project_base"));
        assertFalse(inner.getTenantLineHandler().ignoreTable("project_attachment_record"));
        assertFalse(inner.getTenantLineHandler().ignoreTable("project_operation_log"));
    }

    @Test
    void testServiceProxyAppliesMethodValidation() {
        TenantContextHolder.setTenantId(TENANT_ONE);
        ProjectAttachmentRecordSaveReqVO invalidReqVO = new ProjectAttachmentRecordSaveReqVO();
        invalidReqVO.setObjectCode("project_base");
        invalidReqVO.setBizId(1L);
        invalidReqVO.setFileName("oversized.txt");
        invalidReqVO.setFileUrl("https://files.local/oversized.txt");
        invalidReqVO.setFileType("text/plain");
        invalidReqVO.setFileSize(16L * 1024 * 1024 + 1);
        assertThrows(ConstraintViolationException.class,
                () -> attachmentService.create(invalidReqVO, 30L));

        invalidReqVO.setFileSize(1L);
        invalidReqVO.setRemark("\u3000" + repeat("\uD83D\uDE00", 501) + "\u3000");
        assertInvalidParam(() -> attachmentService.create(invalidReqVO, 30L),
                "备注不能超过 500 个字符");
        String oversizedReason = "\u3000" + repeat("\uD83D\uDE00", 501) + "\u3000";
        assertInvalidParam(() -> attachmentService.delete(1L, 30L, oversizedReason),
                "删除原因不能超过 500 个字符");
    }

    @Test
    void testRealUploadAssociationTenantIsolationAndLogicalDelete() {
        byte[] content = "real attachment fixture".getBytes(StandardCharsets.UTF_8);
        String fileUrl = fileApi.createFile(content, "fixture.txt", "project/attachment", "text/plain");
        FileDO storedFile = fileMapper.selectOne(new LambdaQueryWrapper<FileDO>().eq(FileDO::getUrl, fileUrl));
        createdInfraFileId = storedFile.getId();
        assertEquals("fixture.txt", storedFile.getName());
        assertArrayEquals(content, localFileClient.getContent(storedFile.getPath()));

        TenantContextHolder.setTenantId(TENANT_ONE);
        ProjectBaseDO project = ProjectBaseDO.builder()
                .projectCode("ATTACHMENT-MYSQL-001")
                .projectName("附件真实验证订单")
                .build();
        projectBaseMapper.insert(project);
        ProjectAttachmentRecordSaveReqVO reqVO = new ProjectAttachmentRecordSaveReqVO();
        reqVO.setObjectCode("project_base");
        reqVO.setBizId(project.getId());
        reqVO.setFileName("fixture.txt");
        reqVO.setFileUrl(fileUrl);
        reqVO.setFileType("text/plain");
        reqVO.setFileSize((long) content.length);
        String normalizedRemark = repeat("\uD83D\uDE00", 500);
        reqVO.setRemark("\u3000" + normalizedRemark + "\u3000");

        reqVO.setFileUrl("https://external.invalid/forged.txt");
        assertServiceException(() -> attachmentService.create(reqVO, 30L), ATTACHMENT_FILE_INVALID);
        reqVO.setFileUrl(fileUrl.replace("https://files.local", "https://FILES.local"));
        assertServiceException(() -> attachmentService.create(reqVO, 30L), ATTACHMENT_FILE_INVALID);
        reqVO.setFileUrl(fileUrl);
        reqVO.setFileName("forged.txt");
        assertServiceException(() -> attachmentService.create(reqVO, 30L), ATTACHMENT_FILE_INVALID);
        assertEquals(0L, attachmentMapper.selectCount());
        reqVO.setFileName("fixture.txt");
        reqVO.setFileUrl(fileUrl + "?signature=temporary");

        Long attachmentId = attachmentService.create(reqVO, 30L);
        List<ProjectAttachmentRecordDO> tenantOneList = attachmentService.list("project_base", project.getId());
        assertEquals(1, tenantOneList.size());
        assertEquals(attachmentId, tenantOneList.get(0).getId());
        assertEquals(fileUrl, tenantOneList.get(0).getFileUrl());
        assertEquals(normalizedRemark, tenantOneList.get(0).getRemark());

        TenantContextHolder.setTenantId(TENANT_TWO);
        assertServiceException(() -> attachmentService.list("project_base", project.getId()),
                ATTACHMENT_BIZ_RECORD_NOT_EXISTS);
        assertServiceException(() -> attachmentService.delete(attachmentId, 40L, "跨租户删除"),
                ATTACHMENT_RECORD_NOT_EXISTS);

        TenantContextHolder.setTenantId(TENANT_ONE);
        String normalizedReason = repeat("\uD83D\uDEE0", 500);
        attachmentService.delete(attachmentId, 30L, "\u3000" + normalizedReason + "\u3000");
        assertNull(attachmentMapper.selectById(attachmentId));
        Integer deleted = new JdbcTemplate(dataSource).queryForObject(
                "SELECT CAST(deleted AS UNSIGNED) FROM project_attachment_record WHERE id = ? AND tenant_id = ?",
                Integer.class, attachmentId, TENANT_ONE);
        assertEquals(1, deleted);
        ProjectOperationLogDO operationLog = operationLogMapper.selectOne(
                new LambdaQueryWrapper<ProjectOperationLogDO>()
                        .eq(ProjectOperationLogDO::getObjectCode, "project_base")
                        .eq(ProjectOperationLogDO::getBizId, project.getId())
                        .eq(ProjectOperationLogDO::getActionType, "attachment_delete"));
        assertEquals(normalizedReason, operationLog.getReason());
        assertEquals(30L, operationLog.getOperatorUserId());
        assertTrue(operationLog.getBeforeSnapshot().containsKey("fileUrl"));
        assertArrayEquals(content, localFileClient.getContent(storedFile.getPath()));
    }

    @Test
    void testListOrdersByUploadTimeThenIdDescending() {
        TenantContextHolder.setTenantId(TENANT_ONE);
        ProjectBaseDO project = ProjectBaseDO.builder()
                .projectCode("ATTACHMENT-ORDER-001")
                .projectName("附件排序验证订单")
                .build();
        projectBaseMapper.insert(project);
        LocalDateTime olderTime = LocalDateTime.of(2026, 7, 15, 11, 0);
        LocalDateTime newestTime = LocalDateTime.of(2026, 7, 15, 12, 0);
        insertAttachment(9_100_001L, project.getId(), olderTime);
        insertAttachment(9_100_002L, project.getId(), newestTime);
        insertAttachment(9_100_003L, project.getId(), newestTime);

        List<ProjectAttachmentRecordDO> records = attachmentService.list("project_base", project.getId());

        assertEquals(3, records.size());
        assertEquals(9_100_003L, records.get(0).getId());
        assertEquals(9_100_002L, records.get(1).getId());
        assertEquals(9_100_001L, records.get(2).getId());
    }

    private void insertAttachment(Long id, Long projectId, LocalDateTime uploadTime) {
        attachmentMapper.insert(ProjectAttachmentRecordDO.builder()
                .id(id)
                .objectCode("project_base")
                .bizId(projectId)
                .projectId(projectId)
                .fileName("fixture-" + id + ".txt")
                .fileUrl("https://files.local/fixture-" + id + ".txt")
                .fileType("text/plain")
                .fileSize(1L)
                .uploadUserId(30L)
                .uploadTime(uploadTime)
                .build());
    }

    private void assertInvalidParam(Executable executable, String message) {
        ServiceException failure = assertThrows(ServiceException.class, executable);
        assertEquals(GlobalErrorCodeConstants.BAD_REQUEST.getCode(), failure.getCode());
        assertEquals(message, failure.getMessage());
    }

    private String repeat(String value, int count) {
        return String.join("", Collections.nCopies(count, value));
    }

}
