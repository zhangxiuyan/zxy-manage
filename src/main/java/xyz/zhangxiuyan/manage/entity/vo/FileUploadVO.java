package xyz.zhangxiuyan.manage.entity.vo;

/**
 * 文件上传响应。
 */
public record FileUploadVO(
        String fileId,
        String fileName,
        String downloadUrl,
        String previewUrl,
        Long fileSize,
        String md5,
        String contentType
) {
}
