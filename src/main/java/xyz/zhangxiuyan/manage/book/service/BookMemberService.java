package xyz.zhangxiuyan.manage.book.service;

import xyz.zhangxiuyan.manage.book.entity.BookMember;

public interface BookMemberService {

    /**
     * 校验用户是账本成员，返回成员记录；账本不存在或非成员时抛出业务异常。
     */
    BookMember requireMember(Long bookId, Long userId);

    /**
     * 校验用户是账本所有者。
     */
    BookMember requireOwner(Long bookId, Long userId);

    /**
     * 添加账本成员。同一账本下用户唯一（由服务层校验），重复添加时抛出业务异常。
     */
    void addMember(Long bookId, Long userId, String role);
}
