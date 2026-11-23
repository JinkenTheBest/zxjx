package cn.iocoder.yudao.module.infra.api.file;

import cn.iocoder.yudao.module.infra.api.file.dto.FileValidationRespDTO;

import javax.validation.constraints.NotEmpty;

/**
 * 文件 API 接口
 *
 * @author 芋道源码
 */
public interface FileApi {

    /**
     * 保存文件，并返回文件的访问路径
     *
     * @param content 文件内容
     * @return 文件路径
     */
    default String createFile(byte[] content) {
        return createFile(content, null, null, null);
    }

    /**
     * 保存文件，并返回文件的访问路径
     *
     * @param content 文件内容
     * @param name 文件名称，允许空
     * @return 文件路径
     */
    default String createFile(byte[] content, String name) {
        return createFile(content, name, null, null);
    }

    /**
     * 保存文件，并返回文件的访问路径
     *
     * @param content 文件内容
     * @param name 文件名称，允许空
     * @param directory 目录，允许空
     * @param type 文件的 MIME 类型，允许空
     * @return 文件路径
     */
    String createFile(@NotEmpty(message = "文件内容不能为空") byte[] content,
                      String name, String directory, String type);

    /**
     * 校验文件是否为已有上传记录，且元数据一致
     *
     * @param url 文件访问地址，允许携带临时签名参数
     * @param name 文件名称
     * @param type 文件 MIME 类型
     * @param size 文件大小，单位字节
     * 该接口只验证文件由基础设施管理，不提供用户或租户私有归属判断。
     *
     * @return canonical 文件元数据；不匹配返回 {@code null}
     */
    FileValidationRespDTO validateFile(@NotEmpty(message = "URL 不能为空") String url,
                                       @NotEmpty(message = "文件名称不能为空") String name,
                                       @NotEmpty(message = "文件类型不能为空") String type,
                                       Long size);

    /**
     * 查询当前用户已有上传记录的真实元数据。
     *
     * @param url 文件访问地址，允许携带临时签名参数
     * @param name 文件名称
     * @param userId 经服务端认证的当前用户编号
     * @return 最新匹配记录的元数据；未匹配返回 {@code null}
     */
    FileValidationRespDTO findUploadedFile(@NotEmpty(message = "URL 不能为空") String url,
                                           @NotEmpty(message = "文件名称不能为空") String name, Long userId);

    /**
     * 生成文件预签名地址，用于读取
     *
     * @param url 完整的文件访问地址
     * @param expirationSeconds 访问有效期，单位秒
     * @return 文件预签名地址
     */
    String presignGetUrl(@NotEmpty(message = "URL 不能为空") String url,
                         Integer expirationSeconds);

}
