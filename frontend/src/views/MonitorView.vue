<script setup lang="ts">
import { computed, reactive } from 'vue'
import { ElMessage } from 'element-plus'
import { Connection, Cpu, Timer, TrendCharts } from '@element-plus/icons-vue'
import type { EChartsOption } from 'echarts'
import BaseChart from '../components/BaseChart.vue'
import StatCard from '../components/StatCard.vue'

type FaultKey = 'pool' | 'mq' | 'slowQuery' | 'parseFail'

const faults = reactive<Record<FaultKey, boolean>>({
  pool: false,
  mq: false,
  slowQuery: false,
  parseFail: false,
})

const faultItems: Array<{ key: FaultKey; title: string; desc: string }> = [
  { key: 'pool', title: '连接池耗尽', desc: '模拟 HikariCP 活跃连接打满，触发等待与超时' },
  { key: 'mq', title: 'MQ 积压', desc: '模拟消费堆积、重试队列增长与消费延迟' },
  { key: 'slowQuery', title: '慢查询', desc: '注入约 800ms 的数据库查询延迟' },
  { key: 'parseFail', title: '采集解析失败', desc: '官网返回异常结构，触发解析错误码' },
]

const activeFaults = computed(() => Object.values(faults).filter(Boolean).length)

const stats = computed(() => [
  {
    label: '核心读 QPS',
    value: '1,284',
    trend: '持续 5 分钟',
    hint: 'P99 86 ms',
    tone: 'teal' as const,
    icon: TrendCharts,
  },
  {
    label: '缓存命中率',
    value: '96.8%',
    trend: 'Caffeine + Redis',
    hint: '多级缓存',
    tone: 'indigo' as const,
    icon: Cpu,
  },
  {
    label: 'MQ 积压',
    value: activeFaults.value ? '1,246' : '42',
    trend: activeFaults.value ? '故障注入中' : '消费延迟 18 ms',
    hint: 'RabbitMQ',
    tone: 'amber' as const,
    icon: Connection,
  },
  {
    label: 'Hikari 活跃连接',
    value: faults.pool ? '12 / 12' : '6 / 12',
    trend: faults.pool ? '等待队列 8' : '等待 0',
    hint: '连接池耗尽演练',
    tone: 'rose' as const,
    icon: Timer,
  },
])

const trafficOption = computed<EChartsOption>(() => ({
  animationDuration: 700,
  tooltip: {
    trigger: 'axis',
    backgroundColor: '#0f172a',
    borderWidth: 0,
    textStyle: { color: '#e2e8f0', fontSize: 12 },
  },
  legend: {
    top: 0,
    right: 0,
    icon: 'roundRect',
    itemWidth: 10,
    itemHeight: 10,
    itemGap: 16,
    textStyle: { color: '#64748b', fontSize: 11 },
  },
  grid: { left: 4, right: 8, top: 40, bottom: 4, containLabel: true },
  xAxis: {
    type: 'category',
    boundaryGap: false,
    data: ['08:00', '09:00', '10:00', '11:00', '12:00', '13:00', '14:00', '15:00', '16:00', '17:00', '18:00', '19:00'],
    axisLine: { show: false },
    axisTick: { show: false },
    axisLabel: { color: '#94a3b8', fontSize: 11 },
  },
  yAxis: [
    {
      type: 'value',
      name: 'QPS',
      nameTextStyle: { color: '#94a3b8', fontSize: 10 },
      splitLine: { lineStyle: { color: '#eef2f7' } },
      axisLabel: { color: '#94a3b8', fontSize: 11 },
    },
    {
      type: 'value',
      name: 'P99 (ms)',
      nameTextStyle: { color: '#94a3b8', fontSize: 10 },
      splitLine: { show: false },
      axisLabel: { color: '#94a3b8', fontSize: 11 },
    },
  ],
  series: [
    {
      name: '核心读 QPS',
      type: 'line',
      smooth: true,
      showSymbol: false,
      data: [820, 910, 870, 1020, 980, 1140, 1284, 1210, 1320, 1190, 1260, 1284],
      lineStyle: { width: 3, color: '#0d9488' },
      itemStyle: { color: '#0d9488' },
      areaStyle: { color: 'rgba(13, 148, 136, 0.10)' },
    },
    {
      name: 'P99 延迟',
      type: 'line',
      yAxisIndex: 1,
      smooth: true,
      showSymbol: false,
      data: [72, 75, 74, 82, 79, 84, 86, 81, 88, 83, 85, 86],
      lineStyle: { width: 2, color: '#f59e0b' },
      itemStyle: { color: '#f59e0b' },
    },
  ],
}))

const cacheOption = computed<EChartsOption>(() => ({
  animationDuration: 700,
  tooltip: {
    trigger: 'axis',
    backgroundColor: '#0f172a',
    borderWidth: 0,
    textStyle: { color: '#e2e8f0', fontSize: 12 },
  },
  grid: { left: 4, right: 8, top: 18, bottom: 4, containLabel: true },
  xAxis: {
    type: 'category',
    boundaryGap: false,
    data: ['08:00', '09:00', '10:00', '11:00', '12:00', '13:00', '14:00', '15:00', '16:00', '17:00', '18:00', '19:00'],
    axisLine: { show: false },
    axisTick: { show: false },
    axisLabel: { color: '#94a3b8', fontSize: 10, interval: 2 },
  },
  yAxis: {
    type: 'value',
    min: 80,
    max: 100,
    splitNumber: 4,
    splitLine: { lineStyle: { color: '#eef2f7' } },
    axisLabel: { color: '#94a3b8', fontSize: 10, formatter: '{value}%' },
  },
  series: [
    {
      name: '缓存命中率',
      type: 'line',
      smooth: true,
      showSymbol: false,
      data: [92.4, 93.8, 95.1, 94.7, 96.2, 97.1, 96.6, 96.8, 95.9, 96.4, 97.0, 96.8],
      lineStyle: { width: 3, color: '#4f46e5' },
      itemStyle: { color: '#4f46e5' },
      areaStyle: { color: 'rgba(79, 70, 229, 0.10)' },
    },
  ],
}))

const services = computed(() => [
  {
    name: 'Web 读池',
    detail: 'Tomcat · 2 实例 · 1,284 QPS',
    latency: '12 ms',
    status: 'UP' as const,
  },
  {
    name: 'MySQL 主库',
    detail: 'HikariCP · 活跃 6/12',
    latency: faults.slowQuery ? '812 ms' : '8 ms',
    status: faults.pool || faults.slowQuery ? ('DEGRADED' as const) : ('UP' as const),
  },
  {
    name: 'Redis 缓存',
    detail: 'Pub/Sub 失效 · 命中率 96.8%',
    latency: '2 ms',
    status: 'UP' as const,
  },
  {
    name: 'RabbitMQ',
    detail: faults.mq ? '积压 1,246 · 消费延迟升高' : '4 队列 · 消费延迟 18 ms',
    latency: faults.mq ? '1.2 s' : '18 ms',
    status: faults.mq ? ('DEGRADED' as const) : ('UP' as const),
  },
  {
    name: '规则匹配引擎',
    detail: 'RoaringBitmap · 索引版本 v12',
    latency: '11 ms',
    status: 'UP' as const,
  },
  {
    name: '采集调度',
    detail: faults.parseFail ? '解析失败率 100% · 最近错误 PARSE_ERROR' : '百度 / 网易 · 定时任务正常',
    latency: faults.parseFail ? '—' : '正常',
    status: faults.parseFail ? ('DEGRADED' as const) : ('UP' as const),
  },
])

function resetFaults() {
  faults.pool = false
  faults.mq = false
  faults.slowQuery = false
  faults.parseFail = false
  ElMessage.success('已恢复全部故障开关')
}
</script>

<template>
  <div class="page-stack monitor-page">
    <section class="monitor-bar">
      <div class="monitor-note">
        <span class="soft-pill teal"><span class="dot green" /> 演示数据</span>
        <span class="muted">Redis、RabbitMQ 与故障开关目前为演示数据，采集 / 查询链路已接入后端。</span>
      </div>
      <span class="window-pill">最近 1 小时</span>
    </section>

    <section class="kpi-grid">
      <StatCard
        v-for="item in stats"
        :key="item.label"
        :label="item.label"
        :value="item.value"
        :trend="item.trend"
        :hint="item.hint"
        :tone="item.tone"
        :icon="item.icon"
      />
    </section>

    <section class="chart-grid">
      <div class="surface-card card-pad chart-card">
        <div class="section-head">
          <div>
            <div class="section-kicker">Traffic & latency</div>
            <h3>核心读接口吞吐与延迟</h3>
            <p>QPS 与 P99 延迟趋势，模拟热门开招推送带来的脉冲读流量</p>
          </div>
        </div>
        <BaseChart :option="trafficOption" height="286px" />
      </div>

      <div class="surface-card card-pad chart-card">
        <div class="section-head">
          <div>
            <div class="section-kicker">Cache hit</div>
            <h3>缓存命中率</h3>
            <p>Caffeine + Redis 多级缓存</p>
          </div>
        </div>
        <BaseChart :option="cacheOption" height="286px" />
      </div>
    </section>

    <section class="monitor-grid">
      <div class="surface-card card-pad fault-card">
        <div class="section-head">
          <div>
            <div class="section-kicker">Chaos drills</div>
            <h3>故障演练</h3>
            <p>用于验证连接池、MQ、慢查询和采集解析失败等异常状态</p>
          </div>
          <el-tag :type="activeFaults ? 'warning' : 'success'" effect="light" round>
            {{ activeFaults ? `${activeFaults} 项注入中` : '未注入故障' }}
          </el-tag>
        </div>

        <div class="fault-list">
          <div v-for="item in faultItems" :key="item.key" class="fault-item" :class="{ active: faults[item.key] }">
            <div>
              <div class="fault-title">{{ item.title }}</div>
              <div class="fault-desc">{{ item.desc }}</div>
            </div>
            <el-switch v-model="faults[item.key]" />
          </div>
        </div>

        <div class="fault-foot">
          <span class="muted">开关仅改变前端演示状态，不会影响真实服务</span>
          <el-button size="small" :disabled="!activeFaults" @click="resetFaults">恢复全部</el-button>
        </div>
      </div>

      <div class="surface-card card-pad service-card">
        <div class="section-head">
          <div>
            <div class="section-kicker">Service health</div>
            <h3>依赖与资源状态</h3>
            <p>Web、数据库、缓存、消息队列与规则匹配引擎</p>
          </div>
          <span class="status-ok"><span class="dot green" /> 可观测</span>
        </div>

        <div class="service-list">
          <div v-for="service in services" :key="service.name" class="service-row">
            <div class="service-left">
              <span class="service-dot" :class="service.status" />
              <div>
                <div class="service-name">{{ service.name }}</div>
                <div class="service-detail">{{ service.detail }}</div>
              </div>
            </div>
            <div class="service-right">
              <span class="service-latency num">{{ service.latency }}</span>
              <span class="service-status" :class="service.status">{{ service.status === 'UP' ? '正常' : '降级' }}</span>
            </div>
          </div>
        </div>
      </div>
    </section>
  </div>
</template>

<style scoped>
.monitor-bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.monitor-note {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  font-size: 12px;
}

.window-pill {
  display: inline-flex;
  align-items: center;
  height: 26px;
  padding: 0 10px;
  border-radius: 999px;
  color: #64748b;
  background: #f1f5f9;
  font-size: 11px;
  font-weight: 600;
}

.kpi-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 16px;
}

.chart-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.7fr) minmax(0, 1fr);
  gap: 20px;
}

.chart-card {
  min-width: 0;
  min-height: 380px;
}

.monitor-grid {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1.25fr);
  gap: 20px;
  align-items: stretch;
}

.fault-card,
.service-card {
  min-width: 0;
}

.fault-list {
  display: flex;
  flex-direction: column;
  gap: 9px;
}

.fault-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 12px 13px;
  border: 1px solid #eef2f7;
  border-radius: 12px;
  background: #fbfdff;
  transition: border-color 0.18s ease, background 0.18s ease;
}

.fault-item.active {
  border-color: #fde68a;
  background: #fffdf5;
}

.fault-title {
  color: #334155;
  font-size: 12px;
  font-weight: 700;
}

.fault-desc {
  margin-top: 3px;
  color: #94a3b8;
  font-size: 10px;
  line-height: 1.5;
}

.fault-foot {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-top: 16px;
  padding-top: 14px;
  border-top: 1px solid #f1f5f9;
  font-size: 10px;
}

.status-ok {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  color: #15803d;
  font-size: 11px;
  font-weight: 700;
}

.service-list {
  display: flex;
  flex-direction: column;
}

.service-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  padding: 13px 0;
  border-top: 1px solid #f1f5f9;
}

.service-row:first-child {
  border-top: 0;
  padding-top: 2px;
}

.service-left {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  min-width: 0;
}

.service-dot {
  width: 7px;
  height: 7px;
  margin-top: 5px;
  border-radius: 50%;
  background: #22c55e;
  box-shadow: 0 0 0 4px rgba(34, 197, 94, 0.12);
}

.service-dot.DEGRADED {
  background: #f59e0b;
  box-shadow: 0 0 0 4px rgba(245, 158, 11, 0.13);
}

.service-name {
  color: #334155;
  font-size: 12px;
  font-weight: 700;
}

.service-detail {
  margin-top: 3px;
  color: #94a3b8;
  font-size: 10px;
  line-height: 1.5;
}

.service-right {
  display: flex;
  flex: 0 0 auto;
  flex-direction: column;
  align-items: flex-end;
  gap: 3px;
}

.service-latency {
  color: #64748b;
  font-size: 11px;
  font-weight: 700;
}

.service-status {
  color: #15803d;
  font-size: 10px;
  font-weight: 700;
}

.service-status.DEGRADED {
  color: #b45309;
}

@media (max-width: 1160px) {
  .kpi-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .chart-grid,
  .monitor-grid {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 640px) {
  .kpi-grid {
    grid-template-columns: 1fr;
  }
}
</style>
