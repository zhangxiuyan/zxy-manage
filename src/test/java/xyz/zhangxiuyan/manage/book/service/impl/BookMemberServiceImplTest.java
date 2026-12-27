package xyz.zhangxiuyan.manage.book.service.impl;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import xyz.zhangxiuyan.manage.book.entity.Book;
import xyz.zhangxiuyan.manage.book.entity.BookMember;
import xyz.zhangxiuyan.manage.book.exception.BookErrorCode;
import xyz.zhangxiuyan.manage.book.mapper.BookMapper;
import xyz.zhangxiuyan.manage.book.mapper.BookMemberMapper;
import xyz.zhangxiuyan.manage.exception.BusinessException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookMemberServiceImplTest {

    @Mock
    private BookMapper bookMapper;

    @Mock
    private BookMemberMapper bookMemberMapper;

    @InjectMocks
    private BookMemberServiceImpl service;

    @Test
    @DisplayName("账本不存在时访问被拒绝")
    void requireMember_bookMissing_throwsBookNotFound() {
        when(bookMapper.selectOne(any())).thenReturn(null);

        assertThatThrownBy(() -> service.requireMember(1L, 9L))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getCode()).isEqualTo(BookErrorCode.BOOK_NOT_FOUND.getCode()));
    }

    @Test
    @DisplayName("非成员访问账本被拒绝")
    void requireMember_notMember_throwsAccessDenied() {
        when(bookMapper.selectOne(any())).thenReturn(new Book());
        when(bookMemberMapper.selectOne(any())).thenReturn(null);

        assertThatThrownBy(() -> service.requireMember(1L, 9L))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getCode()).isEqualTo(BookErrorCode.BOOK_ACCESS_DENIED.getCode()));
    }

    @Test
    @DisplayName("成员角色不是所有者时拒绝所有者操作")
    void requireOwner_memberRole_throwsOwnerRequired() {
        when(bookMapper.selectOne(any())).thenReturn(new Book());
        BookMember member = new BookMember();
        member.setRole("member");
        when(bookMemberMapper.selectOne(any())).thenReturn(member);

        assertThatThrownBy(() -> service.requireOwner(1L, 9L))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getCode()).isEqualTo(BookErrorCode.BOOK_OWNER_REQUIRED.getCode()));
    }

    @Test
    @DisplayName("所有者通过校验")
    void requireOwner_owner_returnsMember() {
        when(bookMapper.selectOne(any())).thenReturn(new Book());
        BookMember member = new BookMember();
        member.setRole("owner");
        when(bookMemberMapper.selectOne(any())).thenReturn(member);

        assertThat(service.requireOwner(1L, 9L)).isSameAs(member);
    }

    @Test
    @DisplayName("重复添加成员被拒绝")
    void addMember_existingMembership_throwsMemberExists() {
        when(bookMemberMapper.selectCount(any())).thenReturn(1L);

        assertThatThrownBy(() -> service.addMember(1L, 9L, "member"))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getCode()).isEqualTo(BookErrorCode.BOOK_MEMBER_EXISTS.getCode()));
    }

    @Test
    @DisplayName("新增成员写入成员记录")
    void addMember_newMember_insertsWithRole() {
        when(bookMemberMapper.selectCount(any())).thenReturn(0L);

        service.addMember(1L, 9L, "member");

        ArgumentCaptor<BookMember> captor = ArgumentCaptor.forClass(BookMember.class);
        verify(bookMemberMapper).insert(captor.capture());
        assertThat(captor.getValue().getBookId()).isEqualTo(1L);
        assertThat(captor.getValue().getUserId()).isEqualTo(9L);
        assertThat(captor.getValue().getRole()).isEqualTo("member");
    }
}
