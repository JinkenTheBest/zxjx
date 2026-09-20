package cn.iocoder.yudao.module.project.service.ai.vector.source;

import cn.iocoder.yudao.module.project.dal.dataobject.quality.ProjectReworkRecordDO;
import cn.iocoder.yudao.module.project.dal.mysql.quality.ProjectReworkRecordMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class ProjectReworkKnowledgeSource implements ProjectKnowledgeSource {

    public static final String OBJECT_TYPE = "rework_history";

    private final ProjectReworkRecordMapper reworkRecordMapper;

    @Override
    public String getObjectType() {
        return OBJECT_TYPE;
    }

    @Override
    public List<ProjectKnowledgeSourceDocument> loadProjectDocuments(Long projectId) {
        List<ProjectReworkRecordDO> reworks = reworkRecordMapper.selectListByProjectId(projectId);
        List<ProjectKnowledgeSourceDocument> documents = new ArrayList<>(reworks.size());
        for (ProjectReworkRecordDO rework : reworks) {
            String content = buildContent(rework);
            Map<String, Object> metadata = new LinkedHashMap<>();
            metadata.put("reworkNo", rework.getReworkNo());
            metadata.put("roundNo", rework.getRoundNo());
            metadata.put("status", rework.getStatus());
            documents.add(new ProjectKnowledgeSourceDocument()
                    .setProjectId(rework.getProjectId())
                    .setObjectType(OBJECT_TYPE)
                    .setObjectId(rework.getId())
                    .setTitle("Rework " + rework.getReworkNo())
                    .setSourceHash(ProjectKnowledgeSourceSupport.hash(content))
                    .setChunks(Collections.singletonList(content))
                    .setMetadata(metadata));
        }
        return documents;
    }

    private String buildContent(ProjectReworkRecordDO rework) {
        StringBuilder content = new StringBuilder();
        ProjectKnowledgeSourceSupport.append(content, "reworkNo", rework.getReworkNo());
        ProjectKnowledgeSourceSupport.append(content, "roundNo", rework.getRoundNo());
        ProjectKnowledgeSourceSupport.append(content, "status", rework.getStatus());
        ProjectKnowledgeSourceSupport.append(content, "reason", rework.getReason());
        ProjectKnowledgeSourceSupport.append(content, "requirement", rework.getRequirement());
        ProjectKnowledgeSourceSupport.append(content, "costAmount", rework.getCostAmount());
        ProjectKnowledgeSourceSupport.append(content, "startTime", rework.getStartTime());
        ProjectKnowledgeSourceSupport.append(content, "finishTime", rework.getFinishTime());
        ProjectKnowledgeSourceSupport.append(content, "remark", rework.getRemark());
        return content.toString();
    }

}
