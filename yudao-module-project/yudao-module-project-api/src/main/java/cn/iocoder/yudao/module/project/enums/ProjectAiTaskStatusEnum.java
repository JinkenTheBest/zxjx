package cn.iocoder.yudao.module.project.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

@Getter
@AllArgsConstructor
public enum ProjectAiTaskStatusEnum implements ArrayValuable<String> {

    PENDING("pending", "待执行"),
    RUNNING("running", "执行中"),
    SUCCESS("success", "成功"),
    PARTIAL("partial", "部分成功"),
    FAILED("failed", "失败"),
    CANCELED("canceled", "已取消");

    public static final String[] ARRAYS = Arrays.stream(values())
            .map(ProjectAiTaskStatusEnum::getStatus)
            .toArray(String[]::new);

    private final String status;
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

}
