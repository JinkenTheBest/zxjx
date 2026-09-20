package cn.iocoder.yudao.module.project.service.ai;

public interface ProjectAiTaskExecutorService {

    ProjectAiTaskExecuteResult executePendingTasks(Integer limit);

}
