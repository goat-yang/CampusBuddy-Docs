<script setup>
import { onMounted, ref } from "vue";
import { RouterLink } from "vue-router";
import GradientOrb from "@shared/components/GradientOrb.vue";
import ActivityCard from "@shared/components/ActivityCard.vue";
import LoadingBlock from "@shared/components/LoadingBlock.vue";
import ErrorBlock from "@shared/components/ErrorBlock.vue";
import EmptyState from "@shared/components/EmptyState.vue";
import { getToken } from "@shared/api/client.js";
import { activityApi, recoApi } from "@shared/api/endpoints.js";
import { trackClick, trackImpressions } from "@shared/api/recoTrack.js";
import { useAuthStore } from "@shared/stores/auth.js";

const auth = useAuthStore();

const recoList = ref([]);
const recoDegraded = ref(false);
const recoLoading = ref(true);
const recoError = ref("");

const hotList = ref([]);
const hotLoading = ref(true);
const hotError = ref("");

const chips = [
  { label: "今晚", query: { timeRange: "tonight" } },
  { label: "明天", query: { timeRange: "tomorrow" } },
  { label: "本校区", query: {} },
  { label: "本周", query: { timeRange: "week" } }
];

function chipLink(chip) {
  if (chip.label === "本校区") {
    return { path: "/activities", query: { campus: (auth.me && auth.me.campus) || "BAOSHAN" } };
  }
  return { path: "/activities", query: chip.query };
}

async function loadReco() {
  if (!getToken()) {
    recoList.value = [];
    recoLoading.value = false;
    return;
  }
  recoLoading.value = true;
  recoError.value = "";
  try {
    const data = await recoApi.forYou({ scene: "home", pageNum: 1, pageSize: 6 });
    recoList.value = data.list || [];
    recoDegraded.value = !!data.degraded;
    trackImpressions(recoList.value, "home");
  } catch (e) {
    recoError.value = e.message || "推荐加载失败";
  } finally {
    recoLoading.value = false;
  }
}

async function loadHot() {
  hotLoading.value = true;
  hotError.value = "";
  try {
    const data = await activityApi.hot(6);
    hotList.value = data.list || [];
    trackImpressions(hotList.value, "home");
  } catch (e) {
    hotError.value = e.message || "热门活动加载失败";
  } finally {
    hotLoading.value = false;
  }
}

onMounted(() => {
  loadReco();
  loadHot();
});
</script>

<template>
  <div class="home">
    <section class="hero">
      <div class="container hero-inner">
        <div class="hero-copy">
          <span class="eyebrow">校园搭子 · 上海大学</span>
          <h1>想做的事，<br />不必一个人做。</h1>
          <p class="lead">
            今晚的操场、明天的自习、周末的展览，发一条活动就能找到同校的人。报名是否成功以服务端判定为准，满员与时间冲突都会被拦下。
          </p>
          <div class="hero-actions">
            <RouterLink to="/activities" class="btn btn-primary">浏览活动</RouterLink>
            <RouterLink to="/publish" class="btn btn-ghost">发起一个搭子局</RouterLink>
          </div>
          <div class="chip-row quick-row">
            <RouterLink v-for="chip in chips" :key="chip.label" :to="chipLink(chip)" class="chip">
              {{ chip.label }}
            </RouterLink>
          </div>
        </div>
        <div class="hero-art">
          <GradientOrb :size="380" />
        </div>
      </div>
    </section>

    <section class="container section">
      <div class="section-head">
        <div>
          <h2 class="section-title">为你推荐</h2>
          <p class="section-desc">按兴趣、时间与热度排序，每一条都能看到推荐理由。</p>
        </div>
        <RouterLink to="/activities" class="btn btn-quiet btn-sm">查看全部</RouterLink>
      </div>

      <p v-if="recoDegraded" class="degrade">
        推荐服务暂时降级，当前按时间与热度展示，不影响报名与发布。
      </p>

      <LoadingBlock v-if="recoLoading" :rows="6" />
      <ErrorBlock v-else-if="recoError" :message="recoError" @retry="loadReco" />
      <EmptyState
        v-else-if="!recoList.length"
        title="还没有可推荐的活动"
        desc="换到活动列表看看，或者发起第一场活动。"
        action-text="去发布"
        @action="$router.push('/publish')"
      />
      <div v-else class="grid-cards">
        <ActivityCard
          v-for="(item, index) in recoList"
          :key="item.id"
          :activity="item"
          show-reason
          @open="trackClick(item, index, 'home')"
        />
      </div>
    </section>

    <section class="container section">
      <div class="section-head">
        <div>
          <h2 class="section-title">按热度排序</h2>
          <p class="section-desc">不依赖推荐结果，按已报名人数展示，推荐不可用时也能用。</p>
        </div>
      </div>

      <LoadingBlock v-if="hotLoading" :rows="3" />
      <ErrorBlock v-else-if="hotError" :message="hotError" @retry="loadHot" />
      <EmptyState
        v-else-if="!hotList.length"
        title="暂时没有公开活动"
        desc="审核通过的活动才会出现在这里。"
        action-text="发起活动"
        @action="$router.push('/publish')"
      />
      <div v-else class="grid-cards">
        <ActivityCard
          v-for="(item, index) in hotList"
          :key="item.id"
          :activity="item"
          @open="trackClick(item, index, 'home')"
        />
      </div>
    </section>

    <section class="container section">
      <div class="steps card card-pad">
        <div class="step">
          <span class="step-no">01</span>
          <h3>挑一个活动</h3>
          <p>按类型、校区和时间筛选，名额与截止时间在卡片上直接可见。</p>
        </div>
        <div class="step">
          <span class="step-no">02</span>
          <h3>报名或发起</h3>
          <p>报名可以留一句话给发起人；发起活动需要填写时间、地点与人数。</p>
        </div>
        <div class="step">
          <span class="step-no">03</span>
          <h3>到场并结算</h3>
          <p>活动结束后由发起人标记到场，信用分只通过流水追加。</p>
        </div>
      </div>
    </section>
  </div>
</template>

<style scoped>
.hero {
  position: relative;
  padding: 56px 0 24px;
  overflow: hidden;
}

.hero-inner {
  display: grid;
  grid-template-columns: 1.1fr 0.9fr;
  align-items: center;
  gap: 40px;
}

.hero-copy h1 {
  margin-top: 16px;
  font-size: 56px;
  line-height: 1.12;
  font-weight: 600;
  letter-spacing: -0.025em;
}

.lead {
  margin-top: 20px;
  max-width: 520px;
  font-size: 16px;
  line-height: 1.75;
  color: var(--ink-soft);
}

.hero-actions {
  display: flex;
  gap: 12px;
  margin-top: 28px;
  flex-wrap: wrap;
}

.quick-row {
  margin-top: 24px;
}

.hero-art {
  display: flex;
  justify-content: center;
  align-items: center;
}

.degrade {
  margin-bottom: 16px;
  padding: 12px 16px;
  border-radius: var(--radius-md);
  background: #fff;
  border: 1px solid var(--line);
  font-size: 13px;
  color: var(--ink-soft);
}

.steps {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 32px;
}

.step-no {
  font-size: 12px;
  font-weight: 600;
  letter-spacing: 0.08em;
  color: var(--accent);
}

.step h3 {
  margin-top: 10px;
  font-size: 18px;
  font-weight: 600;
}

.step p {
  margin-top: 8px;
  font-size: 14px;
  line-height: 1.7;
  color: var(--ink-soft);
}

@media (max-width: 1023px) {
  .hero-copy h1 {
    font-size: 42px;
  }

  .hero-art {
    display: none;
  }

  .hero-inner {
    grid-template-columns: 1fr;
  }

  .steps {
    grid-template-columns: 1fr;
    gap: 24px;
  }
}

@media (max-width: 767px) {
  .hero {
    padding: 32px 0 8px;
  }

  .hero-copy h1 {
    font-size: 34px;
  }
}
</style>
