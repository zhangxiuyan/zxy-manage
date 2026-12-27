package xyz.zhangxiuyan.manage.reader.source;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import xyz.zhangxiuyan.manage.exception.BusinessException;
import xyz.zhangxiuyan.manage.reader.config.ReaderOnlineProperties;
import xyz.zhangxiuyan.manage.reader.entity.BookSource;
import xyz.zhangxiuyan.manage.reader.exception.ReaderErrorCode;
import xyz.zhangxiuyan.manage.reader.service.SourceCacheService;
import xyz.zhangxiuyan.manage.reader.service.SourceExecutionLogService;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SourceEngineTest {

    @Mock
    private SafeHttpClient safeHttpClient;
    @Mock
    private SourceRateLimiter rateLimiter;
    @Mock
    private SourceCacheService cacheService;
    @Mock
    private SourceExecutionLogService logService;

    private SourceEngine engine;

    @BeforeEach
    void setUp() {
        ReaderOnlineProperties props = new ReaderOnlineProperties();
        engine = new SourceEngine(safeHttpClient, props, rateLimiter, cacheService, logService, new ObjectMapper());
        lenient().when(rateLimiter.execute(any(), any(), any())).thenAnswer(invocation -> {
            Supplier<?> supplier = invocation.getArgument(2);
            return supplier.get();
        });
        lenient().when(cacheService.getMeta(any())).thenReturn(null);
        lenient().doAnswer(invocation -> null).when(cacheService).putMeta(any(), any());
    }

    private BookSource source(String rawJson) {
        BookSource source = new BookSource();
        source.setId(7L);
        source.setOwnerId(9L);
        source.setName("测试源");
        source.setBookSourceUrl("https://example.com");
        source.setEnabled(1);
        source.setDeleted(0);
        source.setSourceVersion("v1");
        source.setRawJson(rawJson);
        return source;
    }

    private SafeHttpResponse okHtml(String html) {
        return new SafeHttpResponse(200, Map.of("content-type", java.util.List.of("text/html; charset=utf-8")),
                html.getBytes(StandardCharsets.UTF_8), "https://example.com/search", "text/html; charset=utf-8", "utf-8");
    }

    @Test
    @DisplayName("搜索请求组装：{{key}} URL 编码、{{page}} 替换、静态 header 原样透传")
    void searchAssemblesGetRequest() {
        String raw = "{\"bookSourceName\":\"测试源\",\"bookSourceUrl\":\"https://example.com\","
                + "\"searchUrl\":\"/search?q={{key}}&page={{page}}\","
                + "\"header\":\"{\\\"Cookie\\\":\\\"sid=abc\\\",\\\"User-Agent\\\":\\\"UA-X\\\"}\","
                + "\"ruleSearch\":{\"bookList\":\".item\",\"name\":\".title\",\"bookUrl\":\".link@href\"}}";
        when(safeHttpClient.execute(any())).thenReturn(okHtml(
                "<div class='item'><span class='title'>书</span><a class='link' href='/b/1'>x</a></div>"));

        var items = engine.search(9L, source(raw), "斗罗 大陆", 2, false);

        ArgumentCaptor<SafeHttpRequest> captor = ArgumentCaptor.forClass(SafeHttpRequest.class);
        verify(safeHttpClient).execute(captor.capture());
        SafeHttpRequest request = captor.getValue();
        assertThat(request.method()).isEqualTo("GET");
        assertThat(request.url()).isEqualTo("https://example.com/search?q=%E6%96%97%E7%BD%97%20%E5%A4%A7%E9%99%86&page=2");
        assertThat(request.headers()).containsEntry("cookie", "sid=abc").containsEntry("user-agent", "UA-X");
        assertThat(items).hasSize(1);
        verify(logService).record(eq(9L), eq(7L), eq("search"), anyLong(), eq(200), isNull(), eq(false));
    }

    @Test
    @DisplayName("搜索 URL 支持 ,{options} 形式的 POST 选项（body 变量不做 URL 编码）")
    void searchPostOptions() {
        String raw = "{\"bookSourceName\":\"测试源\",\"bookSourceUrl\":\"https://example.com\","
                + "\"searchUrl\":\"/search,{\\\"method\\\":\\\"POST\\\",\\\"body\\\":\\\"kw={{key}}&p={{page}}\\\"}\","
                + "\"ruleSearch\":{\"bookList\":\".item\",\"name\":\".title\",\"bookUrl\":\".link@href\"}}";
        when(safeHttpClient.execute(any())).thenReturn(okHtml("<div class='item'></div>"));

        engine.search(9L, source(raw), "斗罗 大陆", 1, false);

        ArgumentCaptor<SafeHttpRequest> captor = ArgumentCaptor.forClass(SafeHttpRequest.class);
        verify(safeHttpClient).execute(captor.capture());
        SafeHttpRequest request = captor.getValue();
        assertThat(request.method()).isEqualTo("POST");
        assertThat(request.url()).isEqualTo("https://example.com/search");
        assertThat(new String(request.body(), StandardCharsets.UTF_8)).isEqualTo("kw=斗罗 大陆&p=1");
    }

    @Test
    @DisplayName("命中 JS 规则抛出 RULE_UNSUPPORTED 并记录日志")
    void jsRuleUnsupported() {
        String raw = "{\"bookSourceName\":\"测试源\",\"bookSourceUrl\":\"https://example.com\","
                + "\"searchUrl\":\"/search?q={{key}}\",\"ruleSearch\":{\"bookList\":\"@js:result\"}}";
        when(safeHttpClient.execute(any())).thenReturn(okHtml("<html></html>"));

        assertThatThrownBy(() -> engine.search(9L, source(raw), "x", 1, false))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getCode())
                        .isEqualTo(ReaderErrorCode.RULE_UNSUPPORTED.getCode()));
        verify(logService).record(eq(9L), eq(7L), eq("search"), anyLong(), eq(200), any(), eq(false));
    }

    @Test
    @DisplayName("出站被安全策略拦截时映射为 SOURCE_REQUEST_BLOCKED 并标记 policy_blocked")
    void blockedOutboundMapsToError() {
        String raw = "{\"bookSourceName\":\"测试源\",\"bookSourceUrl\":\"https://example.com\","
                + "\"searchUrl\":\"/search?q={{key}}\",\"ruleSearch\":{\"bookList\":\".item\",\"name\":\"span\"}}";
        when(safeHttpClient.execute(any())).thenThrow(
                new OutboundRequestException(OutboundRequestException.Kind.BLOCKED, "prohibited destination address"));

        assertThatThrownBy(() -> engine.search(9L, source(raw), "x", 1, false))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getCode())
                        .isEqualTo(ReaderErrorCode.SOURCE_REQUEST_BLOCKED.getCode()));
        verify(logService).record(eq(9L), eq(7L), eq("search"), anyLong(), isNull(), any(), eq(true));
    }

    @Test
    @DisplayName("停用书源禁止新抓取（除非测试/显式允许）")
    void disabledSourceRejected() {
        BookSource disabled = source("{\"bookSourceName\":\"测试源\",\"bookSourceUrl\":\"https://example.com\"}");
        disabled.setEnabled(0);
        assertThatThrownBy(() -> engine.search(9L, disabled, "x", 1, false))
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getCode())
                        .isEqualTo(ReaderErrorCode.SOURCE_DISABLED.getCode()));
        verify(logService).record(eq(9L), eq(7L), eq("search"), anyLong(), isNull(), any(), eq(false));
    }
}
