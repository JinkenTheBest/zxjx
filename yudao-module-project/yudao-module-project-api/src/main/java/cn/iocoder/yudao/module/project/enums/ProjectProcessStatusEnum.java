package cn.iocoder.yudao.module.project.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

@Getter
@AllArgsConstructor
public enum ProjectProcessStatusEnum implements ArrayValuable<String> {

    PENDING("pending", "待开工"),
    IN_PROGRESS("in_progress", "进行中"),
    PAUSED("paused", "已暂停"),
    PENDING_REVIEW("pending_review", "待交接审核"),
    FINISHED("finished", "已完工"),
    REWORK("rework", "返工"),
    CANCELED("canceled", "已取消");

    public static final String[] ARRAYS = Arrays.stream(values())
            .map(ProjectProcessStatusEnum::getStatus)
            .toArray(String[]::new);

    private final String status;
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

}
