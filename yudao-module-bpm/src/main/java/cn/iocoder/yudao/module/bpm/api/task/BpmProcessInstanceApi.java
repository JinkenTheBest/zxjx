package cn.iocoder.yudao.module.bpm.api.task;

import cn.iocoder.yudao.module.bpm.api.task.dto.BpmProcessInstanceCreateReqDTO;

import javax.validation.Valid;

/**
 * 流程实例 Api 接口
 *
 * @author 芋道源码
 */
public interface BpmProcessInstanceApi {

    /**
     * 创建流程实例（提供给内部）
     *
     * @param userId 用户编号
     * @param reqDTO 创建信息
     * @return 实例的编号
     */
    String createProcessInstance(Long userId, @Valid BpmProcessInstanceCreateReqDTO reqDTO);

    /**
     * 绠＄悊鍛樺彇娑堟祦绋嬪疄渚嬶紙鎻愪緵缁欏唴閮級
     *
     * @param userId 鐢ㄦ埛缂栧彿
     * @param processInstanceId 娴佺▼瀹炰緥缂栧彿
     * @param reason 鍙栨秷鍘熷洜
     */
    void cancelProcessInstanceByAdmin(Long userId, String processInstanceId, String reason);

}
