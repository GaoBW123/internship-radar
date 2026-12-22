package com.example.internshipradar.normalizer;

import com.example.internshipradar.model.RawJobDTO;
import org.apache.commons.codec.digest.DigestUtils;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

@Component
public class JobNormalizer {

    // 计算机类中文关键词（用于过滤销售/人力/法务等非技术岗）
    private static final List<String> CS_CN_KEYWORDS = List.of(
            "研发", "开发", "后端", "服务端", "前端", "客户端", "全栈", "算法", "大模型",
            "智能体", "数据", "安全", "运维", "测试", "测开", "架构",
            "内核", "系统", "云计算", "嵌入式", "机器学习", "深度学习", "人工智能",
            "计算机", "软件", "网络", "引擎", "编译器", "图形", "音视频", "推荐", "搜索", "go语言"
    );

    // 英文关键词按完整单词匹配，避免 ai 命中 Trainee、go 命中 Django 之类误判
    private static final Pattern CS_EN_KEYWORDS = Pattern.compile(
            "(?i)(?<![a-z0-9_])(ai|agent|java|python|golang|c\\+\\+|sre|devops|backend|frontend|fullstack|llm|rag|nlp|cv|algorithm|software)(?![a-z0-9_])"
    );

    // 标准化技术栈词典：标准标签 -> 触发词列表
    private static final Map<String, List<String>> TAG_DICT = Map.ofEntries(
            Map.entry("java", List.of("java", "spring", "jvm", "mybatis")),
            Map.entry("python", List.of("python", "fastapi", "pytorch", "django")),
            Map.entry("go", List.of("golang", "go语言")),
            Map.entry("cpp", List.of("c++", "cpp")),
            Map.entry("agent", List.of("agent", "智能体", "langgraph", "mcp", "multi-agent")),
            Map.entry("llm", List.of("大模型", "llm", "rag", "prompt", "微调", "aigc")),
            Map.entry("backend", List.of("后端", "服务端", "分布式", "高并发", "微服务")),
            Map.entry("data", List.of("数据平台", "数仓", "flink", "spark", "clickhouse", "bi")),
            Map.entry("aiops", List.of("运维", "sre", "aiops", "可观测", "监控")),
            Map.entry("security", List.of("安全", "攻防", "渗透", "风控"))
    );

    public boolean isComputerRelated(RawJobDTO raw) {
        String text = (nullToEmpty(raw.category()) + " " + nullToEmpty(raw.title())).toLowerCase(Locale.ROOT);
        return CS_CN_KEYWORDS.stream().anyMatch(text::contains) || CS_EN_KEYWORDS.matcher(text).find();
    }

    public List<String> normalizeCities(String rawCity) {
        if (rawCity == null || rawCity.isBlank()) return List.of("未知");
        return Arrays.stream(rawCity.split("[/,，、|\\s;；]+"))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(s -> s.endsWith("市") && s.length() > 2 ? s.substring(0, s.length() - 1) : s)
                .distinct()
                .toList();
    }

    public List<String> extractTechTags(RawJobDTO raw) {
        String corpus = (nullToEmpty(raw.title()) + " " + nullToEmpty(raw.description())
                + " " + nullToEmpty(raw.requirement())).toLowerCase();
        return TAG_DICT.entrySet().stream()
                .filter(e -> e.getValue().stream().anyMatch(corpus::contains))
                .map(Map.Entry::getKey)
                .sorted()
                .toList();
    }

    public String computeContentHash(RawJobDTO raw, List<String> cities) {
        // 城市顺序不应影响指纹，先排序再加入
        String cityPart = cities == null ? "" : String.join(",", cities.stream().sorted().toList());
        String canonical = String.join("|",
                normalizeText(raw.title()),
                cityPart,
                normalizeText(raw.description()),
                normalizeText(raw.requirement())
        );
        return DigestUtils.sha256Hex(canonical); // commons-codec 或 Hutool SecureUtil.sha256
    }

    private String normalizeText(String s) {
        return s == null ? "" : s.replaceAll("\\s+", " ").trim();
    }
    private String nullToEmpty(String s) { return s == null ? "" : s; }
}
