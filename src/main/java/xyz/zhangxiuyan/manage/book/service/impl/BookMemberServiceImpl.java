package xyz.zhangxiuyan.manage.book.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import xyz.zhangxiuyan.manage.book.constants.BookConstants;
import xyz.zhangxiuyan.manage.book.entity.Book;
import xyz.zhangxiuyan.manage.book.entity.BookMember;
import xyz.zhangxiuyan.manage.book.exception.BookErrorCode;
import xyz.zhangxiuyan.manage.book.mapper.BookMapper;
import xyz.zhangxiuyan.manage.book.mapper.BookMemberMapper;
import xyz.zhangxiuyan.manage.book.service.BookMemberService;
import xyz.zhangxiuyan.manage.exception.BusinessException;

@Service
@RequiredArgsConstructor
public class BookMemberServiceImpl implements BookMemberService {

    private final BookMapper bookMapper;
    private final BookMemberMapper bookMemberMapper;

    @Override
    public BookMember requireMember(Long bookId, Long userId) {
        Book book = bookMapper.selectOne(new LambdaQueryWrapper<Book>()
                .eq(Book::getId, bookId)
                .eq(Book::getDeleted, BookConstants.NOT_DELETED));
        if (book == null) {
            throw new BusinessException(BookErrorCode.BOOK_NOT_FOUND);
        }
        BookMember member = bookMemberMapper.selectOne(new LambdaQueryWrapper<BookMember>()
                .eq(BookMember::getBookId, bookId)
                .eq(BookMember::getUserId, userId));
        if (member == null) {
            throw new BusinessException(BookErrorCode.BOOK_ACCESS_DENIED);
        }
        return member;
    }

    @Override
    public BookMember requireOwner(Long bookId, Long userId) {
        BookMember member = requireMember(bookId, userId);
        if (!BookConstants.ROLE_OWNER.equals(member.getRole())) {
            throw new BusinessException(BookErrorCode.BOOK_OWNER_REQUIRED);
        }
        return member;
    }

    @Override
    public void addMember(Long bookId, Long userId, String role) {
        Long count = bookMemberMapper.selectCount(new LambdaQueryWrapper<BookMember>()
                .eq(BookMember::getBookId, bookId)
                .eq(BookMember::getUserId, userId));
        if (count != null && count > 0) {
            throw new BusinessException(BookErrorCode.BOOK_MEMBER_EXISTS);
        }

        BookMember member = new BookMember();
        member.setBookId(bookId);
        member.setUserId(userId);
        member.setRole(role);
        bookMemberMapper.insert(member);
    }
}
