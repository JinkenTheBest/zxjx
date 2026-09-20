package cn.iocoder.yudao.module.project.enums.outsourcing;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

@Getter
@AllArgsConstructor
public enum ProjectOutsourcingDedupStatusEnum implements ArrayValuable<String> {

    PENDING("PENDING", "处理中"),
    SUCCEEDED("SUCCEEDED", "已成功");

    public static final String[] ARRAYS = Arrays.stream(values())
            .map(ProjectOutsourcingDedupStatusEnum::getStatus)
            .toArray(String[]::new);

    private final String status;
    private final String name;

    public static boolean isValid(String status) {
        return Arrays.stream(values()).anyMatch(item -> item.status.equals(status));
    }

    @Override
    public String[] array() {
        return ARRAYS;
    }

}
