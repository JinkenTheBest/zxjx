package cn.iocoder.yudao.module.project.service.ai.vector;

import cn.iocoder.yudao.module.project.dal.dataobject.attachment.ProjectAttachmentRecordDO;
import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectReworkRecordDO;
import cn.iocoder.yudao.module.project.dal.dataobject.technical.ProjectTechnicalPrepareDO;
import cn.iocoder.yudao.module.project.dal.mysql.attachment.ProjectAttachmentRecordMapper;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectReworkRecordMapper;
import cn.iocoder.yudao.module.project.dal.mysql.technical.ProjectTechnicalPrepareMapper;
import cn.iocoder.yudao.module.project.service.ai.vector.source.ProjectKnowledgeSourceDocument;
import cn.iocoder.yudao.module.project.service.ai.vector.source.ProjectProcessDocumentKnowledgeSource;
import cn.iocoder.yudao.module.project.service.ai.vector.source.ProjectReworkKnowledgeSource;
import cn.iocoder.yudao.module.project.service.ai.vector.source.ProjectTechnicalDrawingKnowledgeSource;
import org.junit.jupiter.api.Test;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ProjectKnowledgeSourceTest {

    @Test
    void testTechnicalDrawingSource_indexesConfirmedTextAndAttachmentReferencesOnly() {
        ProjectTechnicalPrepareMapper prepareMapper = mock(ProjectTechnicalPrepareMapper.class);
        ProjectAttachmentRecordMapper attachmentMapper = mock(ProjectAttachmentRecordMapper.class);
        ProjectTechnicalPrepareDO prepare = ProjectTechnicalPrepareDO.builder().id(21L).projectId(11L)
                .prepareNo("TP-1").status("confirmed").technicalRequirement("Tolerance 0.1")
                .drawingUrl("https://files/drawing.pdf")
                .customData(Collections.<String, Object>singletonMap(
                        "signedUrl", "https://internal/custom.pdf?token=secret"))
                .build();
        when(prepareMapper.selectConfirmedListByProjectId(11L)).thenReturn(Collections.singletonList(prepare));
        when(attachmentMapper.selectListByObjectCodeAndBizId("project_technical_prepare", 21L))
                .thenReturn(Collections.singletonList(ProjectAttachmentRecordDO.builder()
                        .fileName("drawing.pdf").fileType("pdf").fileUrl("https://files/drawing.pdf").build()));

        ProjectKnowledgeSourceDocument document = new ProjectTechnicalDrawingKnowledgeSource(
                prepareMapper, attachmentMapper).loadProjectDocuments(11L).get(0);

        assertEquals("technical_drawing", document.getObjectType());
        assertTrue(document.getChunks().get(0).contains("Tolerance 0.1"));
        assertTrue(document.getChunks().get(0).contains("attachmentFileName: drawing.pdf"));
        assertFalse(document.getChunks().get(0).contains("https://"));
        assertFalse(document.getChunks().get(0).contains("drawingUrl"));
        assertFalse(document.getChunks().get(0).contains("attachmentFileUrl"));
        assertFalse(document.getChunks().get(0).contains("customData"));
        assertFalse(document.getChunks().get(0).contains("token=secret"));
        assertFalse((Boolean) document.getMetadata().get("attachmentContentExtracted"));
        assertEquals(64, document.getSourceHash().length());
    }

    @Test
    void testProcessSource_usesProjectTaskSnapshot() {
        ProjectProcessTaskMapper mapper = mock(ProjectProcessTaskMapper.class);
        when(mapper.selectListByProjectId(11L)).thenReturn(Collections.singletonList(ProjectProcessTaskDO.builder()
                .id(31L).projectId(11L).processCode("CUT").processName("Cutting")
                .status("finished").remark("Use fixture A").build()));

        ProjectKnowledgeSourceDocument document = new ProjectProcessDocumentKnowledgeSource(mapper)
                .loadProjectDocuments(11L).get(0);

        assertEquals("process_document", document.getObjectType());
        assertTrue(document.getChunks().get(0).contains("processName: Cutting"));
        assertTrue(document.getChunks().get(0).contains("remark: Use fixture A"));
    }

    @Test
    void testReworkSource_indexesHistoricalReasonRequirementAndRound() {
        ProjectReworkRecordMapper mapper = mock(ProjectReworkRecordMapper.class);
        when(mapper.selectListByProjectId(11L)).thenReturn(Collections.singletonList(ProjectReworkRecordDO.builder()
                .id(41L).projectId(11L).reworkNo("RW-1").roundNo(2).status("finished")
                .reason("Scratch").requirement("Polish and reinspect")
                .attachmentUrls(Collections.singletonList("https://internal/rework.pdf?token=secret")).build()));

        ProjectKnowledgeSourceDocument document = new ProjectReworkKnowledgeSource(mapper)
                .loadProjectDocuments(11L).get(0);

        assertEquals("rework_history", document.getObjectType());
        assertTrue(document.getChunks().get(0).contains("reason: Scratch"));
        assertTrue(document.getChunks().get(0).contains("requirement: Polish and reinspect"));
        assertFalse(document.getChunks().get(0).contains("https://"));
        assertFalse(document.getChunks().get(0).contains("attachmentUrls"));
        assertEquals(2, document.getMetadata().get("roundNo"));
    }

}
