package xyz.zhangxiuyan.manage.book.constants;

import java.util.Set;

/**
 * 记账模块常量。
 */
public final class BookConstants {

    private BookConstants() {
    }

    public static final String TYPE_INCOME = "income";
    public static final String TYPE_EXPENSE = "expense";
    public static final String TYPE_TRANSFER = "transfer";
    public static final Set<String> TRANSACTION_TYPES = Set.of(TYPE_INCOME, TYPE_EXPENSE, TYPE_TRANSFER);

    public static final Set<String> ACCOUNT_TYPES = Set.of("cash", "debit", "credit", "alipay", "wechat");

    public static final String ROLE_OWNER = "owner";
    public static final String ROLE_MEMBER = "member";

    public static final Long ROOT_CATEGORY_ID = 0L;

    public static final String DEFAULT_BOOK_NAME = "我的账本";

    public static final int ENABLED = 1;
    public static final int DISABLED = 0;
    public static final int NOT_DELETED = 0;
    public static final int DELETED = 1;
}
