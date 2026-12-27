package xyz.zhangxiuyan.manage.book.service;

import xyz.zhangxiuyan.manage.book.entity.dto.TagSaveDTO;
import xyz.zhangxiuyan.manage.book.entity.vo.TagVO;

import java.util.List;

public interface TagService {

    List<TagVO> list(Long bookId, Long userId);

    void create(Long bookId, TagSaveDTO dto, Long userId);

    void update(Long bookId, Long tagId, TagSaveDTO dto, Long userId);

    void delete(Long bookId, Long tagId, Long userId);
}
