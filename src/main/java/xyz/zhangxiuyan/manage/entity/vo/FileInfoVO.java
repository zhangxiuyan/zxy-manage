package xyz.zhangxiuyan.manage.entity.vo;

import java.time.LocalDateTime;

/**
 * 文件元数据详情。
 */
public record FileInfoVO(
        String fileId,
        String fileName,
        Long fileSize,
        String md5,
        String contentType,
        String fileExt,
        String businessType,
        Long businessId,
        Long uploadUserId,
        LocalDateTime uploadTime,
        String downloadUrl,
        String previewUrl
) {
}
