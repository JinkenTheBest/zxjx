package cn.iocoder.yudao.module.project.service.ai.vector;

import java.util.List;

public interface ProjectQwenEmbeddingProvider {

    String getModel();

    List<Double> embed(String text);

}
