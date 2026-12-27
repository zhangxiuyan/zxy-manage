package xyz.zhangxiuyan.manage.reader.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.multipart.MultipartFile;
import xyz.zhangxiuyan.manage.reader.entity.LibraryBook;
import xyz.zhangxiuyan.manage.reader.entity.dto.LibraryBookQueryDTO;
import xyz.zhangxiuyan.manage.reader.entity.dto.LibraryBookUpdateDTO;
import xyz.zhangxiuyan.manage.reader.entity.vo.LibraryBookVO;

public interface LibraryBookService {

    LibraryBookVO upload(MultipartFile file, Long userId);

    IPage<LibraryBookVO> page(Long userId, LibraryBookQueryDTO query);

    LibraryBookVO get(Long bookId, Long userId);

    LibraryBookVO update(Long bookId, LibraryBookUpdateDTO dto, Long userId);

    void delete(Long bookId, Long userId);

    void streamContent(Long bookId, Long userId, String rangeHeader, String ifRangeHeader,
                       String ifNoneMatchHeader, HttpServletResponse response);

    void streamCover(Long bookId, Long userId, HttpServletResponse response);

    /**
     * 校验书籍存在且属于当前用户，否则抛出 BOOK_NOT_FOUND（不泄露存在性）。
     */
    LibraryBook requireOwnedBook(Long bookId, Long userId);
}
