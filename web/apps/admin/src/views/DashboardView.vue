<script setup>
import { computed, onMounted, ref } from "vue";
import LoadingBlock from "@shared/components/LoadingBlock.vue";
import ErrorBlock from "@shared/components/ErrorBlock.vue";
import { adminApi } from "@shared/api/endpoints.js";
import { CREDIT_LEVEL, typeLabel } from "@shared/utils/format.js";

const overview = ref(null);
const types = ref([]);
const distribution = ref(null);
const loading = ref(true);
const error = ref("");

const metrics = computed(() => {
  const data = overview.value;
  if (!data) return [];
  return [
    { label: "注册用户", value: data.users, suffix: "人" },
    { label: "日活用户", value: data.dau, suffix: "人" },
    { label: "今日新增活动", value: data.todayActivities, suffix: "个" },
    { label: "今日报名", value: data.todayEnrolls, suffix: "次" },
    { label: "成团率", value: (data.groupRate * 100).toFixed(1), suffix: "%" },
    { label: "推荐转化率", value: (data.recoCvr * 100).toFixed(1), suffix: "%" },
    { label: "近 7 日新活动", value: data.last7Activities ?? 0, suffix: "个" },
    { label: "近 30 日新活动", value: data.last30Activities ?? 0, suffix: "个" },
    { label: "近 7 日报名", value: data.last7Enrolls ?? 0, suffix: "次" },
    { label: "近 30 日报名", value: data.last30Enrolls ?? 0, suffix: "次" },
    { label: "推荐曝光", value: data.recoExpose ?? 0, suffix: "次" },
    { label: "推荐点击", value: data.recoClick ?? 0, suffix: "次" },
    { label: "详情浏览", value: data.detailViews ?? 0, suffix: "次" }
  ];
});

const TONE = {
  EXCELLENT: "#1f8a5b",
  GOOD: "#131517",
  NORMAL: "#b26b00",
  RESTRICTED: "#c4322b"
};

const barChart = computed(() => {
  const rows = types.value;
  if (!rows.length) return null;
  const W = 660;
  const H = 260;
  const padL = 40;
  const padB = 34;
  const padT = 20;
  const innerW = W - padL - 12;
  const innerH = H - padB - padT;
  const max = Math.max(...rows.map((row) => row.publishCount), 1);
  const slot = innerW / rows.length;
  const barW = Math.min(48, slot * 0.5);
  return {
    W,
    H,
    padL,
    padT,
    innerH,
    max,
    bars: rows.map((row, index) => {
      const height = (row.publishCount / max) * innerH;
      const x = padL + slot * index + (slot - barW) / 2;
      return {
        key: row.type,
        label: typeLabel(row.type),
        value: row.publishCount,
        x,
        y: padT + innerH - height,
        width: barW,
        height,
        centerX: padL + slot * index + slot / 2,
        baseY: padT + innerH
      };
    })
  };
});

const donut = computed(() => {
  const data = distribution.value;
  if (!data) return null;
  const entries = Object.keys(CREDIT_LEVEL).map((key) => ({
    key,
    label: CREDIT_LEVEL[key].label,
    value: data[key] || 0,
    color: TONE[key]
  }));
  const total = entries.reduce((acc, item) => acc + item.value, 0) || 1;
  const r = 64;
  const c = 2 * Math.PI * r;
  let offset = 0;
  const segments = entries.map((item) => {
    const length = (item.value / total) * c;
    const segment = { ...item, dash: `${length} ${c - length}`, offset: -offset };
    offset += length;
    return segment;
  });
  return { entries, total, r, c, segments };
});

async function load() {
  loading.value = true;
  error.value = "";
  try {
    const [overviewData, typeData, distData] = await Promise.all([
      adminApi.overview(),
      adminApi.typeStats(),
      adminApi.creditDistribution()
    ]);
    overview.value = overviewData;
    types.value = typeData || [];
    distribution.value = distData;
  } catch (e) {
    error.value = e.message || "看板数据加载失败";
  } finally {
    loading.value = false;
  }
}

onMounted(load);
</script>

<template>
  <div>
    <header class="page-head">
      <div>
        <span class="eyebrow">数据看板</span>
        <h1>运营概览</h1>
        <p class="desc">所有数字直接来自接口，前端不做累加或推算。图表为手写 SVG，不引入图表库。</p>
      </div>
      <button class="btn btn-ghost btn-sm" type="button" @click="load">刷新</button>
    </header>

    <LoadingBlock v-if="loading" variant="list" :rows="4" />
    <ErrorBlock v-else-if="error" :message="error" @retry="load" />

    <template v-else>
      <section class="metrics">
        <div v-for="item in metrics" :key="item.label" class="metric card">
          <span class="metric-label">{{ item.label }}</span>
          <span class="metric-value mono-nums">
            {{ item.value }}<em>{{ item.suffix }}</em>
          </span>
        </div>
      </section>

      <div class="charts">
        <section class="card card-pad">
          <div class="chart-head">
            <h2>活动类型发布量</h2>
            <span class="muted small">按 /admin/stats/activity-type</span>
          </div>
          <svg v-if="barChart" :viewBox="`0 0 ${barChart.W} ${barChart.H}`" class="chart" role="img" aria-label="活动类型发布量柱状图">
            <line
              v-for="n in 4"
              :key="n"
              :x1="barChart.padL"
              :x2="barChart.W - 12"
              :y1="barChart.padT + (barChart.innerH / 4) * (n - 1)"
              :y2="barChart.padT + (barChart.innerH / 4) * (n - 1)"
              stroke="rgba(19,21,23,0.08)"
              stroke-width="1"
            />
            <g v-for="bar in barChart.bars" :key="bar.key">
              <rect
                :x="bar.x"
                :y="bar.y"
                :width="bar.width"
                :height="bar.height"
                rx="6"
                fill="#131517"
              />
              <text
                :x="bar.centerX"
                :y="bar.y - 8"
                text-anchor="middle"
                font-size="11"
                fill="#64666A"
              >
                {{ bar.value }}
              </text>
              <text
                :x="bar.centerX"
                :y="bar.baseY + 20"
                text-anchor="middle"
                font-size="11"
                fill="#64666A"
              >
                {{ bar.label }}
              </text>
            </g>
          </svg>
          <p v-else class="muted small">暂无数据</p>
        </section>

        <section class="card card-pad">
          <div class="chart-head">
            <h2>信用分布</h2>
            <span class="muted small">按 /admin/stats/credit-distribution</span>
          </div>
          <div v-if="donut" class="donut-wrap">
            <svg viewBox="0 0 180 180" class="donut" role="img" aria-label="信用档位分布环形图">
              <g transform="translate(90,90) rotate(-90)">
                <circle r="64" fill="none" stroke="rgba(19,21,23,0.06)" stroke-width="18" />
                <circle
                  v-for="segment in donut.segments"
                  :key="segment.key"
                  r="64"
                  fill="none"
                  :stroke="segment.color"
                  stroke-width="18"
                  :stroke-dasharray="segment.dash"
                  :stroke-dashoffset="segment.offset"
                />
              </g>
              <text x="90" y="86" text-anchor="middle" font-size="11" fill="#64666A">总用户</text>
              <text x="90" y="108" text-anchor="middle" font-size="22" font-weight="600" fill="#131517">
                {{ donut.total }}
              </text>
            </svg>
            <ul class="legend">
              <li v-for="item in donut.entries" :key="item.key">
                <i :style="{ background: item.color }" />
                <span>{{ item.label }}</span>
                <strong class="mono-nums">{{ item.value }}</strong>
              </li>
            </ul>
          </div>
          <p v-else class="muted small">暂无数据</p>
        </section>
      </div>

      <footer class="chart-foot">
        <p>数据来源：/admin/stats/overview、/admin/stats/activity-type、/admin/stats/credit-distribution。近 7 日和 30 日是活动创建数和报名数。推荐曝光和推荐点击来自已上报的推荐事件，详情浏览来自登录后的足迹。没有单独的自然列表点击事件，所以这里并列展示这三项真实次数，不计算一个编造的对比点击率。没有事件时就是 0。</p>
        <p>演示数据，非真实校园运营结果。指标口径以数据看板接口定义为准，前端不二次计算。</p>
      </footer>
    </template>
  </div>
</template>

<style scoped>
.page-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
  margin-bottom: 20px;
}

.page-head h1 {
  margin-top: 6px;
  font-size: 28px;
  font-weight: 600;
  letter-spacing: -0.02em;
}

.desc {
  margin-top: 6px;
  font-size: 13px;
  color: var(--ink-soft);
  max-width: 660px;
}

.small {
  font-size: 12px;
}

.metrics {
  display: grid;
  grid-template-columns: repeat(6, minmax(0, 1fr));
  gap: 12px;
}

.metric {
  padding: 16px 18px;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.metric-label {
  font-size: 12px;
  color: var(--ink-soft);
}

.metric-value {
  font-size: 26px;
  font-weight: 600;
  letter-spacing: -0.02em;
}

.metric-value em {
  font-style: normal;
  font-size: 12px;
  font-weight: 400;
  color: var(--ink-soft);
  margin-left: 4px;
}

.charts {
  margin-top: 16px;
  display: grid;
  grid-template-columns: 1.5fr 1fr;
  gap: 16px;
  align-items: start;
}

.chart-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
  flex-wrap: wrap;
}

.chart-head h2 {
  font-size: 17px;
  font-weight: 600;
}

.chart {
  width: 100%;
  height: auto;
}

.donut-wrap {
  display: flex;
  align-items: center;
  gap: 24px;
  flex-wrap: wrap;
}

.donut {
  width: 180px;
  height: 180px;
  flex-shrink: 0;
}

.legend {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 10px;
  font-size: 13px;
}

.legend li {
  display: flex;
  align-items: center;
  gap: 8px;
}

.legend i {
  width: 10px;
  height: 10px;
  border-radius: 3px;
}

.legend strong {
  margin-left: auto;
  font-weight: 600;
}

.legend span {
  color: var(--ink-soft);
}

.chart-foot {
  margin-top: 20px;
  padding-top: 12px;
  border-top: 1px solid var(--line);
  font-size: 12px;
  color: var(--ink-soft);
  line-height: 1.8;
}

@media (max-width: 1200px) {
  .metrics {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }

  .charts {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 767px) {
  .metrics {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
