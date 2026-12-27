package xyz.zhangxiuyan.manage.reader.service;

import xyz.zhangxiuyan.manage.reader.entity.dto.ProgressSaveDTO;
import xyz.zhangxiuyan.manage.reader.entity.vo.ProgressSaveVO;
import xyz.zhangxiuyan.manage.reader.entity.vo.ReadingProgressVO;

public interface ReadingProgressService {

    /**
     * 查询用户在某本书上的进度；不存在时返回 null。
     */
    ReadingProgressVO get(Long bookId, Long userId);

    /**
     * 保存进度（版本乐观并发）。冲突时返回 accepted=false 与服务端当前进度。
     */
    ProgressSaveVO save(Long bookId, Long userId, ProgressSaveDTO dto);
}
