package cn.iocoder.yudao.module.project.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

@Getter
@AllArgsConstructor
public enum ProjectAcceptanceProgressEnum implements ArrayValuable<String> {

    PENDING("pending", "待验收"),
    PARTIAL("partial", "部分验收"),
    COMPLETED("completed", "已完成");

    public static final String[] ARRAYS = Arrays.stream(values())
            .map(ProjectAcceptanceProgressEnum::getProgress)
            .toArray(String[]::new);

    private final String progress;
    private final String name;

    public static boolean isValid(String progress) {
        return Arrays.stream(values()).anyMatch(item -> item.progress.equals(progress));
    }

    @Override
    public String[] array() {
        return ARRAYS;
    }

}
