package cn.iocoder.yudao.module.project.service.cost;

/** 内部成本修订入口，不提供人工直接修改成本的接口。 */
public interface ProjectCostRevisionService {
    Long revise(ProjectCostRevisionReqDTO request);

    /**
     * 明确首次创建的内部入口，不执行幂等重放。
     * 仅034未入账分支使用：调用方必须已持真实调整单、全部来源领料及项目锁，
     * 并在同一事务中证明该来源操作尚未入账；不能仅以未查到修订记录作为首次依据。
     * 唯一键冲突必须让整笔来源事务回滚。原已成功重放及返工继续调用revise。
     * operatorUserId为实际办理人，不能从异步回调线程登录身份推断。
     */
    Long reviseFirstFromLockedSource(ProjectCostRevisionReqDTO request, Long operatorUserId);
}
