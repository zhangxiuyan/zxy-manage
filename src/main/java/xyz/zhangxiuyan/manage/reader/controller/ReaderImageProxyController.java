package xyz.zhangxiuyan.manage.reader.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import xyz.zhangxiuyan.manage.reader.service.ImageProxyService;
import xyz.zhangxiuyan.manage.reader.util.CurrentUser;

import java.time.Duration;

@Tag(name = "阅读-图片代理")
@RestController
@RequestMapping("/reader/proxy")
@RequiredArgsConstructor
public class ReaderImageProxyController {

    private final ImageProxyService imageProxyService;

    @Operation(summary = "代理章节外链图片（鉴权访问，复用 SafeHttpClient 出站策略）")
    @GetMapping("/image")
    public ResponseEntity<byte[]> image(@RequestParam("u") String url,
                                        @RequestParam(value = "sourceId", required = false) Long sourceId) {
        ImageProxyService.ImageData data = imageProxyService.fetch(CurrentUser.id(), url, sourceId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(data.contentType()))
                .cacheControl(CacheControl.maxAge(Duration.ofMinutes(5)).cachePrivate())
                .body(data.bytes());
    }
}
