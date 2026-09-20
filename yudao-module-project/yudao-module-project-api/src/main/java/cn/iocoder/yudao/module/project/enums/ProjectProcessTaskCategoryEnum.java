package cn.iocoder.yudao.module.project.enums;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

@Getter
@AllArgsConstructor
public enum ProjectProcessTaskCategoryEnum implements ArrayValuable<String> {

    UNFINISHED("unfinished", Arrays.asList(
            ProjectProcessStatusEnum.IN_PROGRESS.getStatus(),
            ProjectProcessStatusEnum.PAUSED.getStatus(),
            ProjectProcessStatusEnum.PENDING_REVIEW.getStatus(),
            ProjectProcessStatusEnum.REWORK.getStatus())),
    PENDING("pending", Collections.singletonList(ProjectProcessStatusEnum.PENDING.getStatus())),
    FINISHED("finished", Arrays.asList(
            ProjectProcessStatusEnum.FINISHED.getStatus(),
            ProjectProcessStatusEnum.CANCELED.getStatus()));

    public static final String[] ARRAYS = Arrays.stream(values())
            .map(ProjectProcessTaskCategoryEnum::getCategory)
            .toArray(String[]::new);

    private final String category;
    private final List<String> statuses;

    public static ProjectProcessTaskCategoryEnum valueOfCategory(String category) {
        return Arrays.stream(values())
                .filter(item -> item.category.equals(category))
                .findFirst()
                .orElse(null);
    }

    @Override
    public String[] array() {
        return ARRAYS;
    }
}
