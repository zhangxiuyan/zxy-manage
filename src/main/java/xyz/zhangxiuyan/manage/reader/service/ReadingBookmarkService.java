package xyz.zhangxiuyan.manage.reader.service;

import xyz.zhangxiuyan.manage.reader.entity.dto.BookmarkCreateDTO;
import xyz.zhangxiuyan.manage.reader.entity.vo.ReadingBookmarkVO;

import java.util.List;

public interface ReadingBookmarkService {

    List<ReadingBookmarkVO> list(Long bookId, Long userId);

    ReadingBookmarkVO create(Long bookId, Long userId, BookmarkCreateDTO dto);

    void delete(Long bookId, Long bookmarkId, Long userId);
}
