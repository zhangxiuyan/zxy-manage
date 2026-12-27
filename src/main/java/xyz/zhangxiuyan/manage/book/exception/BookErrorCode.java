package xyz.zhangxiuyan.manage.book.exception;

import xyz.zhangxiuyan.manage.exception.ErrorCode;

/**
 * 记账模块错误码。
 * <p>code 为稳定的数字机器码（返回给前端，按模块分段：401xx 账本、402xx 账户、403xx 分类、
 * 404xx 标签、405xx 流水、406xx 预算），message 为 i18n 消息 key（由 GlobalExceptionHandler 本地化）。</p>
 */
public enum BookErrorCode implements ErrorCode {

    BOOK_NOT_FOUND(40101, "business.book.not.found"),
    BOOK_ACCESS_DENIED(40102, "business.book.access.denied"),
    BOOK_NAME_REQUIRED(40103, "business.book.name.required"),
    BOOK_OWNER_REQUIRED(40104, "business.book.owner.required"),
    BOOK_MEMBER_EXISTS(40105, "business.book.member.exists"),

    ACCOUNT_NOT_FOUND(40201, "business.account.not.found"),
    ACCOUNT_TYPE_INVALID(40202, "business.account.type.invalid"),
    ACCOUNT_NAME_EXISTS(40203, "business.account.name.exists"),
    ACCOUNT_IN_USE(40204, "business.account.in.use"),

    CATEGORY_NOT_FOUND(40301, "business.category.not.found"),
    CATEGORY_TYPE_MISMATCH(40302, "business.category.type.mismatch"),
    CATEGORY_LEVEL_EXCEEDED(40303, "business.category.level.exceeded"),
    CATEGORY_TYPE_INVALID(40304, "business.category.type.invalid"),
    CATEGORY_IN_USE(40305, "business.category.in.use"),
    CATEGORY_HAS_CHILDREN(40306, "business.category.has.children"),

    TAG_NOT_FOUND(40401, "business.tag.not.found"),
    TAG_NAME_EXISTS(40402, "business.tag.name.exists"),
    TAG_IN_USE(40403, "business.tag.in.use"),

    TRANSACTION_NOT_FOUND(40501, "business.transaction.not.found"),
    TRANSACTION_TYPE_INVALID(40502, "business.transaction.type.invalid"),
    INVALID_AMOUNT(40503, "business.transaction.amount.invalid"),
    INVALID_TRANSFER(40504, "business.transaction.transfer.invalid"),
    TRANSACTION_ACCOUNT_REQUIRED(40505, "business.transaction.account.required"),
    TRANSACTION_CATEGORY_REQUIRED(40506, "business.transaction.category.required"),
    TRANSACTION_DATE_REQUIRED(40507, "business.transaction.date.required"),

    BUDGET_NOT_FOUND(40601, "business.budget.not.found"),
    BUDGET_AMOUNT_INVALID(40602, "business.budget.amount.invalid"),
    BUDGET_MONTH_INVALID(40603, "business.budget.month.invalid"),
    BUDGET_CATEGORY_NOT_EXPENSE(40604, "business.budget.category.expense.only");

    private final int code;
    private final String messageKey;

    BookErrorCode(int code, String messageKey) {
        this.code = code;
        this.messageKey = messageKey;
    }

    @Override
    public int getCode() {
        return code;
    }

    @Override
    public String getMessage() {
        return messageKey;
    }
}
