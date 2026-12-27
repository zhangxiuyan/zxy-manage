package xyz.zhangxiuyan.manage.reader.entity.vo;

/**
 * 保存进度结果。accepted=false 时 progress 为服务端当前权威进度（版本冲突）。
 */
public record ProgressSaveVO(
        boolean accepted,
        ReadingProgressVO progress
) {
}
