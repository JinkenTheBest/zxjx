package cn.iocoder.yudao.module.project.service.material;

/** 实仓唯一；项目和供应商只用于业务追踪，不构成库存余额维度。 */
public final class ProjectSingleWarehouse {
    public static final Long PROJECT_ID = 0L;
    public static final String CODE = "default";
    public static final String NAME = "默认仓库";

    private ProjectSingleWarehouse() { }

    public static boolean isPhysical(String code) {
        return code == null || !code.trim().regionMatches(true, 0, "outsourcing:", 0, 12);
    }

    public static String normalize(String code) {
        if (!isPhysical(code)) {
            throw new IllegalArgumentException("供应商处材料不属于仓库库存，不能记入仓库余额");
        }
        return CODE;
    }
}
