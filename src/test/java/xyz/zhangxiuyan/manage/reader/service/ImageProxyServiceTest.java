package xyz.zhangxiuyan.manage.reader.service;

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
import xyz.zhangxiuyan.manage.reader.source.OutboundRequestException;
import xyz.zhangxiuyan.manage.reader.source.SafeHttpClient;
import xyz.zhangxiuyan.manage.reader.source.SafeHttpRequest;
import xyz.zhangxiuyan.manage.reader.source.SafeHttpResponse;
import xyz.zhangxiuyan.manage.reader.source.SourceRateLimiter;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ImageProxyServiceTest {

    @Mock
    private SafeHttpClient safeHttpClient;
    @Mock
    private SourceRateLimiter rateLimiter;
    @Mock
    private BookSourceService bookSourceService;

    private ImageProxyService service;

    private static final byte[] PNG = {
            (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13, 'I', 'H', 'D', 'R',
            0, 0, 0, 1
    };

    @BeforeEach
    void setUp() {
        service = new ImageProxyService(safeHttpClient, rateLimiter, bookSourceService,
                new ReaderOnlineProperties());
    }

    private SafeHttpResponse response(String contentType, byte[] body) {
        return new SafeHttpResponse(200, Map.of("content-type", List.of(contentType)), body,
                "https://img.example.com/a.png", contentType, null);
    }

    @Test
    @DisplayName("合法图片返回内容并命中按用户+URL 的短期缓存")
    void returnsImageAndCaches() {
        when(safeHttpClient.execute(any())).thenReturn(response("image/png", PNG));

        ImageProxyService.ImageData first = service.fetch(9L, "https://img.example.com/a.png", null);
        ImageProxyService.ImageData second = service.fetch(9L, "https://img.example.com/a.png", null);

        assertThat(first.contentType()).isEqualTo("image/png");
        assertThat(first.bytes()).isEqualTo(PNG);
        assertThat(second.bytes()).isEqualTo(PNG);
        verify(safeHttpClient, times(1)).execute(any());
        verify(rateLimiter, times(1)).consumeQuota(9L);
    }

    @Test
    @DisplayName("按书源补齐 Referer 防盗链头")
    void addsSourceReferer() {
        BookSource source = new BookSource();
        source.setId(5L);
        source.setOwnerId(9L);
        source.setBookSourceUrl("https://book.example.com");
        when(bookSourceService.requireOwnedSource(9L, 5L)).thenReturn(source);
        when(safeHttpClient.execute(any())).thenReturn(response("image/png", PNG));

        service.fetch(9L, "https://img.example.com/a.png", 5L);

        ArgumentCaptor<SafeHttpRequest> captor = ArgumentCaptor.forClass(SafeHttpRequest.class);
        verify(safeHttpClient).execute(captor.capture());
        assertThat(captor.getValue().headers()).containsEntry("Referer", "https://book.example.com");
    }

    @Test
    @DisplayName("非图片 Content-Type（含 SVG）被拒绝")
    void rejectsNonImage() {
        when(safeHttpClient.execute(any())).thenReturn(response("text/html", "<html/>".getBytes()));
        assertBlocked(() -> service.fetch(9L, "https://evil.example.com/a", null));

        when(safeHttpClient.execute(any())).thenReturn(response("image/svg+xml", "<svg/>".getBytes()));
        assertBlocked(() -> service.fetch(9L, "https://evil.example.com/b.svg", null));
    }

    @Test
    @DisplayName("出站策略拦截/超限映射为 IMAGE_PROXY_BLOCKED")
    void mapsOutboundBlocked() {
        when(safeHttpClient.execute(any())).thenThrow(
                new OutboundRequestException(OutboundRequestException.Kind.TOO_LARGE, "response too large"));
        assertBlocked(() -> service.fetch(9L, "https://img.example.com/big.png", null));
    }

    private void assertBlocked(Runnable action) {
        assertThatThrownBy(action::run)
                .isInstanceOf(BusinessException.class)
                .satisfies(e -> assertThat(((BusinessException) e).getCode())
                        .isEqualTo(ReaderErrorCode.IMAGE_PROXY_BLOCKED.getCode()));
    }
}
