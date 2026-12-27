package xyz.zhangxiuyan.manage.book.service;

import xyz.zhangxiuyan.manage.book.entity.dto.BookCreateDTO;
import xyz.zhangxiuyan.manage.book.entity.dto.BookUpdateDTO;
import xyz.zhangxiuyan.manage.book.entity.vo.BookVO;

import java.util.List;

public interface BookService {

    /**
     * 当前用户的账本列表；无任何账本时自动创建默认账本与种子分类。
     */
    List<BookVO> listMine(Long userId);

    BookVO create(BookCreateDTO dto, Long userId);

    void update(Long bookId, BookUpdateDTO dto, Long userId);

    void delete(Long bookId, Long userId);
}
