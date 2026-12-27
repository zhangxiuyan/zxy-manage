package xyz.zhangxiuyan.manage.book.service;

import xyz.zhangxiuyan.manage.book.entity.dto.CategorySaveDTO;
import xyz.zhangxiuyan.manage.book.entity.vo.CategoryVO;

import java.util.List;

public interface CategoryService {

    /**
     * 两级分类树，type 为空时返回收入 + 支出。
     */
    List<CategoryVO> tree(Long bookId, String type, Long userId);

    void create(Long bookId, CategorySaveDTO dto, Long userId);

    void update(Long bookId, Long categoryId, CategorySaveDTO dto, Long userId);

    void delete(Long bookId, Long categoryId, Long userId);
}
