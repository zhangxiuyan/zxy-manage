package xyz.zhangxiuyan.manage.service.impl;

import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletResponse;
import xyz.zhangxiuyan.manage.entity.SysFile;
import xyz.zhangxiuyan.manage.exception.BusinessException;
import xyz.zhangxiuyan.manage.mapper.SysFileMapper;
import xyz.zhangxiuyan.manage.service.FileStorageService;

import java.io.ByteArrayInputStream;
import java.io.UnsupportedEncodingException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FileServiceImplTest {

    @Mock
    private SysFileMapper sysFileMapper;

    @Mock
    private FileStorageService fileStorageService;

    @Mock
    private AsyncDownloadLogger asyncDownloadLogger;

    private FileServiceImpl fileService;

    @BeforeEach
    void setUp() {
        fileService = new FileServiceImpl(sysFileMapper, fileStorageService, asyncDownloadLogger);
    }

    @Test
    @DisplayName("preview returns 200 with inline disposition, ETag, cache headers, and body")
    void preview_returns200WithInlineDispositionAndCacheHeaders() throws UnsupportedEncodingException {
        Long fileId = 1L;
        SysFile file = buildFile(fileId, "test.pdf", 100L, "abc-md5", "application/pdf", "pdf");
        when(sysFileMapper.selectById(fileId)).thenReturn(file);
        when(fileStorageService.retrieve(file.getFilePath()))
                .thenReturn(new ByteArrayInputStream("test-content".getBytes()));

        MockHttpServletResponse response = new MockHttpServletResponse();

        fileService.preview(fileId, response, null, null);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(response.getHeader("Content-Disposition")).startsWith("inline;");
        assertThat(response.getHeader("ETag")).isEqualTo("\"abc-md5\"");
        assertThat(response.getHeader("Cache-Control")).isEqualTo("private, max-age=3600, must-revalidate");
        assertThat(response.getHeader("Accept-Ranges")).isEqualTo("bytes");
        assertThat(response.getContentAsString()).isEqualTo("test-content");
    }

    @Test
    @DisplayName("preview returns 304 when If-None-Match matches ETag")
    void preview_returns304_whenEtagMatches() {
        Long fileId = 1L;
        SysFile file = buildFile(fileId, "test.pdf", 100L, "abc-md5", "application/pdf", "pdf");
        when(sysFileMapper.selectById(fileId)).thenReturn(file);

        MockHttpServletResponse response = new MockHttpServletResponse();

        fileService.preview(fileId, response, null, "\"abc-md5\"");

        assertThat(response.getStatus()).isEqualTo(304);
        assertThat(response.getContentAsByteArray()).isEmpty();
        verifyNoInteractions(fileStorageService);
    }

    @Test
    @DisplayName("preview throws BusinessException when file not found")
    void preview_throws_whenFileNotFound() {
        Long fileId = 999L;
        when(sysFileMapper.selectById(fileId)).thenReturn(null);

        MockHttpServletResponse response = new MockHttpServletResponse();

        assertThatThrownBy(() -> fileService.preview(fileId, response, null, null))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    @DisplayName("preview with bytes=0-499 returns 206 and Content-Range")
    void preview_range_first500_returns206() {
        Long fileId = 1L;
        SysFile file = buildFile(fileId, "test.mp4", 1000L, "abc-md5", "video/mp4", "mp4");
        when(sysFileMapper.selectById(fileId)).thenReturn(file);
        byte[] body = new byte[500];
        when(fileStorageService.retrieveRange(file.getFilePath(), 0L, 499L))
                .thenReturn(new ByteArrayInputStream(body));

        MockHttpServletResponse response = new MockHttpServletResponse();

        fileService.preview(fileId, response, "bytes=0-499", null);

        assertThat(response.getStatus()).isEqualTo(206);
        assertThat(response.getHeader("Content-Range")).isEqualTo("bytes 0-499/1000");
        assertThat(response.getHeader("Content-Length")).isEqualTo("500");
    }

    @Test
    @DisplayName("preview with bytes=500- returns 206 with end=total-1")
    void preview_range_openEnd_returns206() {
        Long fileId = 1L;
        SysFile file = buildFile(fileId, "test.mp4", 1000L, "abc-md5", "video/mp4", "mp4");
        when(sysFileMapper.selectById(fileId)).thenReturn(file);
        byte[] body = new byte[500];
        when(fileStorageService.retrieveRange(file.getFilePath(), 500L, 999L))
                .thenReturn(new ByteArrayInputStream(body));

        MockHttpServletResponse response = new MockHttpServletResponse();

        fileService.preview(fileId, response, "bytes=500-", null);

        assertThat(response.getStatus()).isEqualTo(206);
        assertThat(response.getHeader("Content-Range")).isEqualTo("bytes 500-999/1000");
    }

    @Test
    @DisplayName("preview with bytes=-500 returns 206 with last 500 bytes")
    void preview_range_suffix_returns206() {
        Long fileId = 1L;
        SysFile file = buildFile(fileId, "test.mp4", 1000L, "abc-md5", "video/mp4", "mp4");
        when(sysFileMapper.selectById(fileId)).thenReturn(file);
        byte[] body = new byte[500];
        when(fileStorageService.retrieveRange(file.getFilePath(), 500L, 999L))
                .thenReturn(new ByteArrayInputStream(body));

        MockHttpServletResponse response = new MockHttpServletResponse();

        fileService.preview(fileId, response, "bytes=-500", null);

        assertThat(response.getStatus()).isEqualTo(206);
        assertThat(response.getHeader("Content-Range")).isEqualTo("bytes 500-999/1000");
    }

    @Test
    @DisplayName("preview with out-of-range bytes returns 416")
    void preview_range_outOfRange_returns416() {
        Long fileId = 1L;
        SysFile file = buildFile(fileId, "test.mp4", 1000L, "abc-md5", "video/mp4", "mp4");
        when(sysFileMapper.selectById(fileId)).thenReturn(file);

        MockHttpServletResponse response = new MockHttpServletResponse();

        fileService.preview(fileId, response, "bytes=1000-2000", null);

        assertThat(response.getStatus()).isEqualTo(416);
        assertThat(response.getHeader("Content-Range")).isEqualTo("bytes */1000");
        verifyNoInteractions(fileStorageService);
    }

    @Test
    @DisplayName("preview with multi-range bytes returns 416")
    void preview_range_multiRange_returns416() {
        Long fileId = 1L;
        SysFile file = buildFile(fileId, "test.mp4", 1000L, "abc-md5", "video/mp4", "mp4");
        when(sysFileMapper.selectById(fileId)).thenReturn(file);

        MockHttpServletResponse response = new MockHttpServletResponse();

        fileService.preview(fileId, response, "bytes=0-100,200-300", null);

        assertThat(response.getStatus()).isEqualTo(416);
        verifyNoInteractions(fileStorageService);
    }

    @Test
    @DisplayName("preview with SVG file forces attachment disposition (XSS hardening)")
    void preview_svg_forcesAttachmentDisposition() {
        Long fileId = 1L;
        SysFile file = buildFile(fileId, "xss.svg", 100L, "abc-md5", "image/svg+xml", "svg");
        when(sysFileMapper.selectById(fileId)).thenReturn(file);
        when(fileStorageService.retrieve(file.getFilePath()))
                .thenReturn(new ByteArrayInputStream("<svg/>".getBytes()));

        MockHttpServletResponse response = new MockHttpServletResponse();

        fileService.preview(fileId, response, null, null);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(response.getHeader("Content-Disposition")).startsWith("attachment;");
        assertThat(response.getHeader("ETag")).isNull();
        assertThat(response.getHeader("Cache-Control")).isNull();
        assertThat(response.getHeader("Accept-Ranges")).isNull();
    }

    private SysFile buildFile(Long id, String name, Long size, String md5, String contentType, String ext) {
        SysFile file = new SysFile();
        file.setId(id);
        file.setFileName(name);
        file.setFilePath("/manage/default/2026-07-22/" + md5 + "." + ext);
        file.setFileSize(size);
        file.setFileMd5(md5);
        file.setContentType(contentType);
        file.setFileExt(ext);
        file.setDeleted(0);
        return file;
    }
}
