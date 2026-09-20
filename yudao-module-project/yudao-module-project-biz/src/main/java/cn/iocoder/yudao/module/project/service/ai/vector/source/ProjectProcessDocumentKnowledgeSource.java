package cn.iocoder.yudao.module.project.service.ai.vector.source;

import cn.iocoder.yudao.module.project.dal.dataobject.process.ProjectProcessTaskDO;
import cn.iocoder.yudao.module.project.dal.mysql.process.ProjectProcessTaskMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class ProjectProcessDocumentKnowledgeSource implements ProjectKnowledgeSource {

    public static final String OBJECT_TYPE = "process_document";

    private final ProjectProcessTaskMapper processTaskMapper;

    @Override
    public String getObjectType() {
        return OBJECT_TYPE;
    }

    @Override
    public List<ProjectKnowledgeSourceDocument> loadProjectDocuments(Long projectId) {
        List<ProjectProcessTaskDO> tasks = processTaskMapper.selectListByProjectId(projectId);
        List<ProjectKnowledgeSourceDocument> documents = new ArrayList<>(tasks.size());
        for (ProjectProcessTaskDO task : tasks) {
            String content = buildContent(task);
            Map<String, Object> metadata = new LinkedHashMap<>();
            metadata.put("processCode", task.getProcessCode());
            metadata.put("status", task.getStatus());
            metadata.put("sortNo", task.getSortNo());
            documents.add(new ProjectKnowledgeSourceDocument()
                    .setProjectId(task.getProjectId())
                    .setObjectType(OBJECT_TYPE)
                    .setObjectId(task.getId())
                    .setTitle("Process " + task.getProcessCode() + " " + task.getProcessName())
                    .setSourceHash(ProjectKnowledgeSourceSupport.hash(content))
                    .setChunks(Collections.singletonList(content))
                    .setMetadata(metadata));
        }
        return documents;
    }

    private String buildContent(ProjectProcessTaskDO task) {
        StringBuilder content = new StringBuilder();
        ProjectKnowledgeSourceSupport.append(content, "processCode", task.getProcessCode());
        ProjectKnowledgeSourceSupport.append(content, "processName", task.getProcessName());
        ProjectKnowledgeSourceSupport.append(content, "status", task.getStatus());
        ProjectKnowledgeSourceSupport.append(content, "sortNo", task.getSortNo());
        ProjectKnowledgeSourceSupport.append(content, "weightPercent", task.getWeightPercent());
        ProjectKnowledgeSourceSupport.append(content, "progressPercent", task.getProgressPercent());
        ProjectKnowledgeSourceSupport.append(content, "startTime", task.getStartTime());
        ProjectKnowledgeSourceSupport.append(content, "finishTime", task.getFinishTime());
        ProjectKnowledgeSourceSupport.append(content, "remark", task.getRemark());
        return content.toString();
    }

}
