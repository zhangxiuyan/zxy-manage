package xyz.zhangxiuyan.manage.reader.util;

import java.text.Normalizer;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 换源章节匹配打分：归一化标题 + 章节序号距离 + 当前章正文前 100 字指纹。
 */
public final class ChapterMatcher {

    public static final double WEIGHT_TITLE = 0.6;
    public static final double WEIGHT_ORDER = 0.2;
    public static final double WEIGHT_FINGERPRINT = 0.2;

    private static final Pattern CHAPTER_NUMBER_PATTERN =
            Pattern.compile("^第([零一二三四五六七八九十百千万两0-9]+)[章节回卷]");
    private static final Pattern TAG_PATTERN = Pattern.compile("<[^>]+>");
    private static final Pattern KEEP_CHARS = Pattern.compile("[^\\p{L}\\p{N}]+");

    private ChapterMatcher() {
    }

    /**
     * 标题归一化：NFKC 规范化、小写、去除空白与标点符号，仅保留字母/数字/CJK。
     */
    public static String normalizeTitle(String title) {
        if (title == null) {
            return "";
        }
        String normalized = Normalizer.normalize(title, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
        return KEEP_CHARS.matcher(normalized).replaceAll("");
    }

    /**
     * 标题相似度：完全一致 1.0；包含关系 0.75；章节号相同 0.8；否则按字符二元组 Jaccard * 0.7。
     */
    public static double titleScore(String current, String candidate) {
        String a = normalizeTitle(current);
        String b = normalizeTitle(candidate);
        if (a.isEmpty() || b.isEmpty()) {
            return 0.0;
        }
        if (a.equals(b)) {
            return 1.0;
        }
        if (a.length() >= 2 && b.length() >= 2 && (a.contains(b) || b.contains(a))) {
            return 0.75;
        }
        Integer numA = extractChapterNumber(current);
        Integer numB = extractChapterNumber(candidate);
        if (numA != null && numA.equals(numB)) {
            return 0.8;
        }
        double jaccard = bigramJaccard(a, b);
        return Math.min(0.7, jaccard * 0.7);
    }

    /**
     * 序号距离得分：距离越近越接近 1；当前序号未知时返回中性 0.5。
     */
    public static double orderScore(int currentIndex, int candidateIndex) {
        if (currentIndex < 0) {
            return 0.5;
        }
        double scale = Math.max(20.0, currentIndex + 1.0);
        double distance = Math.abs(currentIndex - candidateIndex);
        return Math.max(0.0, 1.0 - Math.min(1.0, distance / scale));
    }

    /**
     * 正文指纹相似度：取归一化文本前 100 字（char units）的字符二元组 Jaccard。
     */
    public static double fingerprintScore(String fingerprintA, String fingerprintB) {
        if (fingerprintA == null || fingerprintB == null || fingerprintA.isEmpty() || fingerprintB.isEmpty()) {
            return 0.0;
        }
        String a = fingerprintA.length() > 100 ? fingerprintA.substring(0, 100) : fingerprintA;
        String b = fingerprintB.length() > 100 ? fingerprintB.substring(0, 100) : fingerprintB;
        if (a.equals(b)) {
            return 1.0;
        }
        return bigramJaccard(a, b);
    }

    /**
     * 从正文（HTML 或纯文本）提取归一化后的前 N 字指纹。
     */
    public static String normalizeContentPrefix(String content, int maxChars) {
        if (content == null || content.isBlank()) {
            return "";
        }
        String text = TAG_PATTERN.matcher(content).replaceAll(" ");
        text = Normalizer.normalize(text, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
        text = KEEP_CHARS.matcher(text).replaceAll("");
        if (text.length() > maxChars) {
            return text.substring(0, maxChars);
        }
        return text;
    }

    /**
     * 综合得分：有指纹时 0.6*标题 + 0.2*序号 + 0.2*指纹；无指纹时按权重重新归一化（0.75/0.25）。
     */
    public static double combinedScore(double titleScore, double orderScore, Double fingerprintScore) {
        if (fingerprintScore == null) {
            double total = WEIGHT_TITLE + WEIGHT_ORDER;
            return (WEIGHT_TITLE * titleScore + WEIGHT_ORDER * orderScore) / total;
        }
        return WEIGHT_TITLE * titleScore + WEIGHT_ORDER * orderScore + WEIGHT_FINGERPRINT * fingerprintScore;
    }

    /**
     * 从 "第12章 xxx" 或 "第一百二十三章 xxx" 中提取章节号；无法识别返回 null。
     */
    public static Integer extractChapterNumber(String title) {
        if (title == null) {
            return null;
        }
        String normalized = Normalizer.normalize(title.trim(), Normalizer.Form.NFKC);
        Matcher matcher = CHAPTER_NUMBER_PATTERN.matcher(normalized);
        if (!matcher.find()) {
            return null;
        }
        String raw = matcher.group(1);
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException ignored) {
            // 尝试解析中文数字
        }
        int value = chineseToInt(raw);
        return value > 0 ? value : null;
    }

    private static int chineseToInt(String raw) {
        int result = 0;
        int section = 0;
        int number = 0;
        for (char ch : raw.toCharArray()) {
            int digit = chineseDigit(ch);
            if (digit >= 0) {
                number = digit;
                continue;
            }
            int unit = chineseUnit(ch);
            if (unit > 0) {
                if (number == 0) {
                    number = 1;
                }
                section += number * unit;
                number = 0;
            }
        }
        result += section + number;
        return result;
    }

    private static int chineseDigit(char ch) {
        return switch (ch) {
            case '零', '〇' -> 0;
            case '一' -> 1;
            case '二', '两' -> 2;
            case '三' -> 3;
            case '四' -> 4;
            case '五' -> 5;
            case '六' -> 6;
            case '七' -> 7;
            case '八' -> 8;
            case '九' -> 9;
            default -> -1;
        };
    }

    private static int chineseUnit(char ch) {
        return switch (ch) {
            case '十' -> 10;
            case '百' -> 100;
            case '千' -> 1000;
            case '万' -> 10000;
            default -> -1;
        };
    }

    private static double bigramJaccard(String a, String b) {
        if (a.length() < 2 || b.length() < 2) {
            return a.equals(b) ? 1.0 : 0.0;
        }
        Set<String> setA = bigrams(a);
        Set<String> setB = bigrams(b);
        if (setA.isEmpty() || setB.isEmpty()) {
            return 0.0;
        }
        int intersection = 0;
        for (String gram : setA) {
            if (setB.contains(gram)) {
                intersection++;
            }
        }
        int union = setA.size() + setB.size() - intersection;
        return union == 0 ? 0.0 : (double) intersection / union;
    }

    private static Set<String> bigrams(String text) {
        Set<String> grams = new HashSet<>();
        for (int i = 0; i + 1 < text.length(); i++) {
            grams.add(text.substring(i, i + 2));
        }
        return grams;
    }
}
