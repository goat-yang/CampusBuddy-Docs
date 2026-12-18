<script setup>
import { computed, onMounted, ref, watch } from "vue";
import { useRoute } from "vue-router";
import LoadingBlock from "@shared/components/LoadingBlock.vue";
import ErrorBlock from "@shared/components/ErrorBlock.vue";
import CreditBadge from "@shared/components/CreditBadge.vue";
import { userApi } from "@shared/api/endpoints.js";
import { CAMPUS_LABEL, maskNickname } from "@shared/utils/format.js";

const route = useRoute();

const profile = ref(null);
const loading = ref(true);
const error = ref("");

const displayName = computed(() => (profile.value ? maskNickname(profile.value.nickname) : "同学"));

function reviewScore(summary) {
  if (!summary || summary.avgScore == null || summary.avgScore === "") return "--";
  const score = Number(summary.avgScore);
  if (!Number.isFinite(score)) return "--";
  return Number.isInteger(score) ? String(score) : score.toFixed(1);
}

async function load() {
  loading.value = true;
  error.value = "";
  try {
    profile.value = await userApi.profile(route.params.id);
  } catch (e) {
    error.value = e.message || "用户资料加载失败";
    profile.value = null;
  } finally {
    loading.value = false;
  }
}

onMounted(load);
watch(() => route.params.id, load);
</script>

<template>
  <div class="container page">
    <LoadingBlock v-if="loading" :rows="2" />
    <ErrorBlock v-else-if="error" :message="error" @retry="load" />

    <template v-else-if="profile">
      <section class="card card-pad hero">
        <div class="avatar">{{ displayName.slice(0, 1) }}</div>
        <div class="who">
          <h1>{{ displayName }}</h1>
          <p class="muted small">
            {{ profile.college || "学院未填写" }}
            <span v-if="profile.campus"> · {{ CAMPUS_LABEL[profile.campus] || "校区未填写" }}</span>
          </p>
        </div>
        <CreditBadge :level="profile.creditLevel" :score="profile.creditScore" />
      </section>

      <div class="grid">
        <section class="card card-pad">
          <h2>公开信息</h2>
          <dl class="facts">
            <div>
              <dt>参与活动</dt>
              <dd class="mono-nums">{{ profile.historyCount }} 次</dd>
            </div>
            <div>
              <dt>收到的评价</dt>
              <dd class="mono-nums">
                {{ reviewScore(profile.reviewSummary) }} 分 ·
                {{ profile.reviewSummary ? profile.reviewSummary.count : 0 }} 条
              </dd>
            </div>
            <div>
              <dt>信用档位</dt>
              <dd>{{ profile.creditLevel }}</dd>
            </div>
          </dl>
          <p v-if="profile.bio" class="bio">{{ profile.bio }}</p>
        </section>

        <section class="card card-pad note">
          <h2>隐私说明</h2>
          <p>为保护隐私，公开主页不展示学号、邮箱与联系方式，昵称也做脱敏处理。</p>
          <p>如需联系对方，请在活动详情页报名，由活动内的沟通方式完成。</p>
        </section>
      </div>
    </template>
  </div>
</template>

<style scoped>
.hero {
  display: flex;
  align-items: center;
  gap: 16px;
  flex-wrap: wrap;
}

.avatar {
  width: 64px;
  height: 64px;
  border-radius: 50%;
  background: var(--ink);
  color: #fff;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 22px;
  font-weight: 600;
}

.who h1 {
  font-size: 24px;
  font-weight: 600;
}

.small {
  font-size: 12px;
}

.grid {
  margin-top: 16px;
  display: grid;
  grid-template-columns: 1.4fr 1fr;
  gap: 16px;
  align-items: start;
}

h2 {
  font-size: 18px;
  font-weight: 600;
  margin-bottom: 12px;
}

.facts {
  margin: 0;
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
}

.facts dt {
  font-size: 12px;
  color: var(--ink-soft);
}

.facts dd {
  margin: 4px 0 0;
  font-size: 15px;
}

.bio {
  margin-top: 16px;
  padding-top: 16px;
  border-top: 1px solid var(--line);
  font-size: 14px;
  color: var(--muted);
  line-height: 1.7;
}

.note p {
  font-size: 13px;
  color: var(--ink-soft);
  line-height: 1.7;
  margin-bottom: 8px;
}

@media (max-width: 1023px) {
  .grid {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 767px) {
  .facts {
    grid-template-columns: 1fr;
  }
}
</style>
