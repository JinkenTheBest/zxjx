package cn.iocoder.yudao.module.project.service.ai.vector.source;

import cn.iocoder.yudao.module.project.dal.dataobject.attachment.ProjectAttachmentRecordDO;
import cn.iocoder.yudao.module.project.dal.dataobject.technical.ProjectTechnicalPrepareDO;
import cn.iocoder.yudao.module.project.dal.mysql.attachment.ProjectAttachmentRecordMapper;
import cn.iocoder.yudao.module.project.dal.mysql.technical.ProjectTechnicalPrepareMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class ProjectTechnicalDrawingKnowledgeSource implements ProjectKnowledgeSource {

    public static final String OBJECT_TYPE = "technical_drawing";
    private static final String ATTACHMENT_OBJECT_CODE = "project_technical_prepare";

    private final ProjectTechnicalPrepareMapper technicalPrepareMapper;
    private final ProjectAttachmentRecordMapper attachmentRecordMapper;

    @Override
    public String getObjectType() {
        return OBJECT_TYPE;
    }

    @Override
    public List<ProjectKnowledgeSourceDocument> loadProjectDocuments(Long projectId) {
        List<ProjectTechnicalPrepareDO> prepares = technicalPrepareMapper.selectConfirmedListByProjectId(projectId);
        List<ProjectKnowledgeSourceDocument> documents = new ArrayList<>(prepares.size());
        for (ProjectTechnicalPrepareDO prepare : prepares) {
            List<ProjectAttachmentRecordDO> attachments = attachmentRecordMapper
                    .selectListByObjectCodeAndBizId(ATTACHMENT_OBJECT_CODE, prepare.getId());
            String content = buildContent(prepare, attachments);
            Map<String, Object> metadata = new LinkedHashMap<>();
            metadata.put("prepareNo", prepare.getPrepareNo());
            metadata.put("status", prepare.getStatus());
            metadata.put("attachmentContentExtracted", false);
            documents.add(new ProjectKnowledgeSourceDocument()
                    .setProjectId(prepare.getProjectId())
                    .setObjectType(OBJECT_TYPE)
                    .setObjectId(prepare.getId())
                    .setTitle("Technical preparation " + prepare.getPrepareNo())
                    .setSourceHash(ProjectKnowledgeSourceSupport.hash(content))
                    .setChunks(Collections.singletonList(content))
                    .setMetadata(metadata));
        }
        return documents;
    }

    private String buildContent(ProjectTechnicalPrepareDO prepare, List<ProjectAttachmentRecordDO> attachments) {
        StringBuilder content = new StringBuilder();
        ProjectKnowledgeSourceSupport.append(content, "prepareNo", prepare.getPrepareNo());
        ProjectKnowledgeSourceSupport.append(content, "processRequirement", prepare.getProcessRequirement());
        ProjectKnowledgeSourceSupport.append(content, "technicalRequirement", prepare.getTechnicalRequirement());
        ProjectKnowledgeSourceSupport.append(content, "safetyRequirement", prepare.getSafetyRequirement());
        ProjectKnowledgeSourceSupport.append(content, "remark", prepare.getRemark());
        for (ProjectAttachmentRecordDO attachment : attachments) {
            ProjectKnowledgeSourceSupport.append(content, "attachmentFileName", attachment.getFileName());
            ProjectKnowledgeSourceSupport.append(content, "attachmentFileType", attachment.getFileType());
            ProjectKnowledgeSourceSupport.append(content, "attachmentRemark", attachment.getRemark());
        }
        return content.toString();
    }

}
