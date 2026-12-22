package com.example.internshipradar.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Data
@Component
@ConfigurationProperties(prefix = "radar.crawl")
public class CrawlProperties {

    /** 翻页请求间隔（毫秒），防止触发官网频率限制 */
    private long requestIntervalMs = 800L;

    /** 单次单站点最大翻页数，防止接口异常死循环 */
    private int maxPagesPerSite = 30;

    /** 防反爬误删比例红线：本次抓取量低于历史在线数该比例时禁止推进下线 */
    private double safeOfflineRatio = 0.30;

    /** 连续未探测到多少轮后标记为 OFFLINE */
    private int missOfflineThreshold = 3;

    /** 全量采集时并发抓取的来源数量；单个来源内部仍按 requestIntervalMs 限速 */
    private int concurrency = 3;

    /** HTTP 连接与读取超时（秒） */
    private int connectTimeoutSec = 10;
    private int readTimeoutSec = 15;

    /** 官网已按职位类别筛选后，默认关闭本地“计算机类关键词”二次过滤 */
    private boolean localComputerFilterEnabled = false;

    private BaiduProps baidu = new BaiduProps();
    private NeteaseProps netease = new NeteaseProps();
    private MeituanProps meituan = new MeituanProps();
    private BilibiliProps bilibili = new BilibiliProps();
    private AlibabaProps alibaba = new AlibabaProps();
    private XiaohongshuProps xiaohongshu = new XiaohongshuProps();
    private KuaishouProps kuaishou = new KuaishouProps();

    @Data
    public static class BaiduProps {
        private String listUrl = "https://talent.baidu.com/httservice/getPostListNew";
        private List<String> recruitTypes = List.of("INTERN", "CAMPUS");
        /** 官网职位类别编码：1=技术；留空表示不限制类别 */
        private List<String> postTypes = List.of("1");
    }

    @Data
    public static class NeteaseProps {
        private String listUrl = "https://campus.163.com/api/campuspc/position/getJobList";
        /** key: CAMPUS, value: 网易校招项目 projectId */
        private Map<String, String> projectIds = new LinkedHashMap<>();

        /** 网易实习（hr.163.com）岗位列表接口 */
        private String hrListUrl = "https://hr.163.com/api/hr163/position/queryPage";

        /** hr.163.com 招聘类型：1=实习 */
        private int hrWorkType = 1;

        /** 是否采集 hr.163.com 实习岗位 */
        private boolean hrEnabled = true;

        /** 校招职位类别编码：1=技术，2=人工智能；接口单次只能传一个类别 */
        private List<String> campusPositionTypes = List.of("1", "2");

        /** 实习职位类别编码：01=技术，03=游戏程序，05=游戏测试，07=人工智能 */
        private List<String> hrPostTypes = List.of("01", "03", "05", "07");
    }

    @Data
    public static class MeituanProps {
        private String listUrl = "https://zhaopin.meituan.com/api/official/job/getJobList";
        /** 官网列表接口实测支持 200 条/页；不使用详情接口，避免一次性放大请求量 */
        private int pageSize = 200;
        /** 业务类型：CAMPUS=校招正式，INTERN=实习 */
        private List<String> jobTypes = List.of("INTERN", "CAMPUS");
        /** 服务端无职类筛选，本地按 jobFamily 过滤；留空表示不限制 */
        private String jobFamilyFilter = "技术类";
    }

    @Data
    public static class BilibiliProps {
        private String csrfUrl = "https://jobs.bilibili.com/api/auth/v1/csrf/token";
        private String listUrl = "https://jobs.bilibili.com/api/campus/position/positionList";
        private int pageSize = 100;
        private List<String> positionTypes = List.of("INTERN", "CAMPUS");
        /** 官方职类编码：01=技术类，13=AI类；填 ["01"] 或 ["01","13"] */
        private List<String> postCodeList = List.of("01");
    }

    @Data
    public static class AlibabaProps {
        private String csrfUrl = "https://campus-talent.alibaba.com/campus/position";
        private String batchUrl = "https://campus-talent.alibaba.com/searchCondition/listBatch";
        private String searchUrl = "https://campus-talent.alibaba.com/position/search";
        private String channel = "new_campus_group_official_site";
        private String language = "zh";
        /** 岗位类别编码：11=技术类；留空表示不限制 */
        private String subCategories = "11";
        private int pageSize = 100;
    }

    @Data
    public static class XiaohongshuProps {
        private String listUrl = "https://job.xiaohongshu.com/websiterecruit/position/pageQueryPosition";
        private int pageSize = 100;
        /** 官方筛选项：tech=技术类；留空表示不限制 */
        private String jobTypeFilter = "tech";
        private List<String> positionTypes = List.of("INTERN", "CAMPUS");
    }

    @Data
    public static class KuaishouProps {
        /**
         * campus.kuaishou.cn/robots.txt 当前为 User-agent: * / Disallow: /。
         * 默认关闭；确认拿到站点授权后，才通过环境变量开启。
         */
        private boolean enabled = false;
        private String listUrl = "https://campus.kuaishou.cn/recruit/campus/e/api/v1/open/positions/simple";
        private String projectListUrl = "https://campus.kuaishou.cn/recruit/campus/e/api/v1/open/sub-project/list";
        private int pageSize = 100;
        private List<String> positionTypes = List.of("INTERN", "CAMPUS");
        /** 官方职类：tech 已停用；技术/研发由 algorithm + engeering 覆盖 */
        private List<String> positionCategoryCodes = List.of("algorithm", "engeering");
    }
}
