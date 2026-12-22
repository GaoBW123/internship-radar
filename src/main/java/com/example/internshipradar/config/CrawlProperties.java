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

    /** HTTP 连接与读取超时（秒） */
    private int connectTimeoutSec = 10;
    private int readTimeoutSec = 15;

    /** 官网已按职位类别筛选后，默认关闭本地“计算机类关键词”二次过滤 */
    private boolean localComputerFilterEnabled = false;

    private BaiduProps baidu = new BaiduProps();
    private NeteaseProps netease = new NeteaseProps();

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
}
