package cn.iocoder.yudao.module.project.service.ai;

import cn.iocoder.yudao.module.project.dal.dataobject.project.ProjectBaseDO;
import cn.iocoder.yudao.module.project.dal.dataobject.report.ProjectWorkReportDO;
import cn.iocoder.yudao.module.project.dal.mysql.project.ProjectBaseMapper;
import cn.iocoder.yudao.module.project.dal.mysql.report.ProjectWorkReportMapper;
import cn.iocoder.yudao.module.project.enums.ProjectWorkReportStatusEnum;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDate;
import java.util.Collections;
import java.util.List;

/**
 * Read-only application boundary for the project business summary.
 */
@Service
@Validated
public class ProjectAiBusinessSummaryService {

    private final ProjectBaseMapper projectBaseMapper;
    private final ProjectWorkReportMapper projectWorkReportMapper;
    private final ProjectAiBusinessSummaryAnalyzer analyzer;
    private final ProjectAiBusinessSummaryTextGenerator textGenerator;

    @Autowired
    public ProjectAiBusinessSummaryService(ProjectBaseMapper projectBaseMapper,
            ProjectWorkReportMapper projectWorkReportMapper, ProjectAiBusinessSummaryAnalyzer analyzer,
            ObjectProvider<ProjectAiBusinessSummaryTextGenerator> textGeneratorProvider) {
        this.projectBaseMapper = projectBaseMapper;
        this.projectWorkReportMapper = projectWorkReportMapper;
        this.analyzer = analyzer;
        this.textGenerator = textGeneratorProvider.getIfAvailable();
    }

    public ProjectAiBusinessSummaryService(ProjectBaseMapper projectBaseMapper,
            ProjectWorkReportMapper projectWorkReportMapper, ProjectAiBusinessSummaryAnalyzer analyzer) {
        this.projectBaseMapper = projectBaseMapper;
        this.projectWorkReportMapper = projectWorkReportMapper;
        this.analyzer = analyzer;
        this.textGenerator = null;
    }

    public ProjectAiBusinessSummaryAnalyzer.SummaryResult analyze() {
        return analyze(LocalDate.now());
    }

    public ProjectAiBusinessSummaryAnalyzer.SummaryResult analyze(LocalDate asOfDate) {
        List<ProjectBaseDO> projects = projectBaseMapper.selectListForDashboardSummary();
        List<ProjectWorkReportDO> reports = projectWorkReportMapper.selectListForDashboardWorkHours(
                ProjectWorkReportStatusEnum.NORMAL.getStatus());
        return analyzer.analyze(projects == null ? Collections.emptyList() : projects,
                reports == null ? Collections.emptyList() : reports, asOfDate, textGenerator);
    }
}
