package xyz.zhangxiuyan.manage.reader.util;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import xyz.zhangxiuyan.manage.exception.BusinessException;
import xyz.zhangxiuyan.manage.reader.constants.ReaderConstants;
import xyz.zhangxiuyan.manage.reader.exception.ReaderErrorCode;

/**
 * 阅读进度/书签的格式特定位置载荷：序列化、反序列化与字段校验。
 *
 * <ul>
 *   <li>EPUB: {@code {cfi}}</li>
 *   <li>PDF: {@code {page, scrollOffset}}（scrollOffset 归一化 0..1）</li>
 *   <li>TXT: {@code {charOffset, encoding}}</li>
 *   <li>DOCX / Markdown: {@code {anchor, paragraphIndex, charOffset}}</li>
 * </ul>
 */
public final class ReaderLocationCodec {

    public record EpubLocation(String cfi) {
    }

    public record PdfLocation(Integer page, Double scrollOffset) {
    }

    public record TxtLocation(Long charOffset, String encoding) {
    }

    public record TextDocumentLocation(String anchor, Integer paragraphIndex, Integer charOffset) {
    }

    public record OnlineLocation(String chapterId, String chapterUrl, String chapterTitle,
                                 Integer chapterIndex, Integer paragraphIndex, Integer charOffset) {
    }

    private ReaderLocationCodec() {
    }

    public static boolean isSupportedType(String locationType) {
        return locationType != null && ReaderConstants.LOCATION_TYPES.contains(locationType);
    }

    /**
     * 校验位置载荷是否符合对应格式的最小结构要求。
     */
    public static void validate(String locationType, JsonNode location) {
        if (!isSupportedType(locationType) || location == null || !location.isObject()) {
            throw new BusinessException(ReaderErrorCode.PROGRESS_INVALID);
        }
        switch (locationType) {
            case ReaderConstants.FORMAT_EPUB -> {
                if (text(location, "cfi") == null) {
                    throw new BusinessException(ReaderErrorCode.PROGRESS_INVALID);
                }
            }
            case ReaderConstants.FORMAT_PDF -> {
                if (!nonNegativeInt(location, "page") || !number(location, "scrollOffset")) {
                    throw new BusinessException(ReaderErrorCode.PROGRESS_INVALID);
                }
            }
            case ReaderConstants.FORMAT_TXT -> {
                if (!nonNegativeLong(location, "charOffset")) {
                    throw new BusinessException(ReaderErrorCode.PROGRESS_INVALID);
                }
            }
            case ReaderConstants.FORMAT_DOCX, ReaderConstants.FORMAT_MARKDOWN -> {
                if (!nonNegativeInt(location, "paragraphIndex")) {
                    throw new BusinessException(ReaderErrorCode.PROGRESS_INVALID);
                }
            }
            case ReaderConstants.FORMAT_ONLINE -> {
                if (text(location, "chapterUrl") == null) {
                    throw new BusinessException(ReaderErrorCode.PROGRESS_INVALID);
                }
                if (location.has("chapterIndex") && !nonNegativeInt(location, "chapterIndex")) {
                    throw new BusinessException(ReaderErrorCode.PROGRESS_INVALID);
                }
                if (location.has("paragraphIndex") && !nonNegativeInt(location, "paragraphIndex")) {
                    throw new BusinessException(ReaderErrorCode.PROGRESS_INVALID);
                }
                if (location.has("charOffset") && !nonNegativeLong(location, "charOffset")) {
                    throw new BusinessException(ReaderErrorCode.PROGRESS_INVALID);
                }
            }
            default -> throw new BusinessException(ReaderErrorCode.PROGRESS_INVALID);
        }
    }

    public static String serialize(Object location, ObjectMapper mapper) {
        try {
            return mapper.writeValueAsString(location);
        } catch (Exception e) {
            throw new BusinessException(ReaderErrorCode.PROGRESS_INVALID);
        }
    }

    /**
     * 将数据库中存储的 JSON 反序列化为对应格式的位置记录；无法解析时返回 null。
     */
    public static Object deserialize(String locationType, String json, ObjectMapper mapper) {
        if (json == null || json.isBlank() || !isSupportedType(locationType)) {
            return null;
        }
        try {
            return switch (locationType) {
                case ReaderConstants.FORMAT_EPUB -> mapper.readValue(json, EpubLocation.class);
                case ReaderConstants.FORMAT_PDF -> mapper.readValue(json, PdfLocation.class);
                case ReaderConstants.FORMAT_TXT -> mapper.readValue(json, TxtLocation.class);
                case ReaderConstants.FORMAT_DOCX, ReaderConstants.FORMAT_MARKDOWN ->
                        mapper.readValue(json, TextDocumentLocation.class);
                case ReaderConstants.FORMAT_ONLINE -> mapper.readValue(json, OnlineLocation.class);
                default -> null;
            };
        } catch (Exception e) {
            return null;
        }
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || !value.isTextual()) {
            return null;
        }
        String text = value.asText();
        return text.isBlank() ? null : text;
    }

    private static boolean number(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value != null && value.isNumber();
    }

    private static boolean nonNegativeInt(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value != null && value.isIntegralNumber() && value.asInt() >= 0;
    }

    private static boolean nonNegativeLong(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value != null && value.isIntegralNumber() && value.asLong() >= 0;
    }
}
