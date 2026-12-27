package xyz.zhangxiuyan.manage.book.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import xyz.zhangxiuyan.manage.book.constants.BookConstants;
import xyz.zhangxiuyan.manage.book.entity.Book;
import xyz.zhangxiuyan.manage.book.entity.BookCategory;
import xyz.zhangxiuyan.manage.book.entity.BookMember;
import xyz.zhangxiuyan.manage.book.entity.dto.BookCreateDTO;
import xyz.zhangxiuyan.manage.book.entity.dto.BookUpdateDTO;
import xyz.zhangxiuyan.manage.book.entity.vo.BookVO;
import xyz.zhangxiuyan.manage.book.mapper.BookCategoryMapper;
import xyz.zhangxiuyan.manage.book.mapper.BookMapper;
import xyz.zhangxiuyan.manage.book.mapper.BookMemberMapper;
import xyz.zhangxiuyan.manage.book.service.BookMemberService;
import xyz.zhangxiuyan.manage.book.service.BookService;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class BookServiceImpl implements BookService {

    /**
     * 新账本的种子分类（仅一级分类）。
     */
    private static final List<SeedCategory> SEED_CATEGORIES = List.of(
            new SeedCategory("餐饮", BookConstants.TYPE_EXPENSE),
            new SeedCategory("交通", BookConstants.TYPE_EXPENSE),
            new SeedCategory("购物", BookConstants.TYPE_EXPENSE),
            new SeedCategory("居住", BookConstants.TYPE_EXPENSE),
            new SeedCategory("娱乐", BookConstants.TYPE_EXPENSE),
            new SeedCategory("医疗", BookConstants.TYPE_EXPENSE),
            new SeedCategory("教育", BookConstants.TYPE_EXPENSE),
            new SeedCategory("人情", BookConstants.TYPE_EXPENSE),
            new SeedCategory("其他", BookConstants.TYPE_EXPENSE),
            new SeedCategory("工资", BookConstants.TYPE_INCOME),
            new SeedCategory("奖金", BookConstants.TYPE_INCOME),
            new SeedCategory("投资收益", BookConstants.TYPE_INCOME),
            new SeedCategory("其他", BookConstants.TYPE_INCOME)
    );

    private final BookMapper bookMapper;
    private final BookMemberMapper bookMemberMapper;
    private final BookCategoryMapper bookCategoryMapper;
    private final BookMemberService bookMemberService;

    @Override
    @Transactional
    public List<BookVO> listMine(Long userId) {
        List<BookMember> members = bookMemberMapper.selectList(new LambdaQueryWrapper<BookMember>()
                .eq(BookMember::getUserId, userId));
        if (!members.isEmpty()) {
            List<Long> bookIds = members.stream().map(BookMember::getBookId).distinct().toList();
            List<Book> books = bookMapper.selectList(new LambdaQueryWrapper<Book>()
                    .in(Book::getId, bookIds)
                    .eq(Book::getDeleted, BookConstants.NOT_DELETED)
                    .orderByAsc(Book::getCreateTime));
            if (!books.isEmpty()) {
                Map<Long, BookMember> memberByBook = members.stream()
                        .collect(Collectors.toMap(BookMember::getBookId, Function.identity(), (a, b) -> a));
                return books.stream()
                        .map(book -> toVO(book, memberByBook.get(book.getId()).getRole()))
                        .toList();
            }
        }
        Book book = createBook(BookConstants.DEFAULT_BOOK_NAME, null, userId);
        return List.of(toVO(book, BookConstants.ROLE_OWNER));
    }

    @Override
    @Transactional
    public BookVO create(BookCreateDTO dto, Long userId) {
        Book book = createBook(dto.name().trim(), dto.remark(), userId);
        return toVO(book, BookConstants.ROLE_OWNER);
    }

    @Override
    public void update(Long bookId, BookUpdateDTO dto, Long userId) {
        bookMemberService.requireOwner(bookId, userId);
        Book update = new Book();
        update.setId(bookId);
        update.setName(dto.name().trim());
        update.setRemark(dto.remark());
        bookMapper.updateById(update);
    }

    @Override
    public void delete(Long bookId, Long userId) {
        bookMemberService.requireOwner(bookId, userId);
        bookMapper.update(null, new LambdaUpdateWrapper<Book>()
                .set(Book::getDeleted, BookConstants.DELETED)
                .eq(Book::getId, bookId)
                .eq(Book::getDeleted, BookConstants.NOT_DELETED));
    }

    private Book createBook(String name, String remark, Long userId) {
        Book book = new Book();
        book.setName(name);
        book.setOwnerId(userId);
        book.setRemark(remark);
        book.setDeleted(BookConstants.NOT_DELETED);
        bookMapper.insert(book);

        bookMemberService.addMember(book.getId(), userId, BookConstants.ROLE_OWNER);

        seedCategories(book.getId());
        return book;
    }

    private void seedCategories(Long bookId) {
        int sort = 0;
        for (SeedCategory seed : SEED_CATEGORIES) {
            BookCategory category = new BookCategory();
            category.setBookId(bookId);
            category.setName(seed.name());
            category.setType(seed.type());
            category.setParentId(BookConstants.ROOT_CATEGORY_ID);
            category.setSort(sort++);
            category.setEnabled(BookConstants.ENABLED);
            category.setDeleted(BookConstants.NOT_DELETED);
            bookCategoryMapper.insert(category);
        }
    }

    private BookVO toVO(Book book, String role) {
        return new BookVO(
                String.valueOf(book.getId()),
                book.getName(),
                String.valueOf(book.getOwnerId()),
                book.getRemark(),
                role,
                book.getCreateTime());
    }

    private record SeedCategory(String name, String type) {
    }
}
