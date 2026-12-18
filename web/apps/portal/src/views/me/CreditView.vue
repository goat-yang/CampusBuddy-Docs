<script setup>
import { computed, onMounted, ref } from "vue";
import ErrorBlock from "@shared/components/ErrorBlock.vue";
import LoadingBlock from "@shared/components/LoadingBlock.vue";
import Pager from "@shared/components/Pager.vue";
import CreditBadge from "@shared/components/CreditBadge.vue";
import { creditApi, userApi } from "@shared/api/endpoints.js";
import { useToastStore } from "@shared/stores/toast.js";
import { formatDateTime } from "@shared/utils/format.js";
import { useAuthStore } from "@shared/stores/auth.js";

const auth = useAuthStore();
const toast = useToastStore();

const rule = ref(null);
const ruleError = ref("");
const logs = ref([]);
const total = ref(0);
const pageNum = ref(1);
const pageSize = 10;
const loading = ref(true);
const error = ref("");

const me = computed(() => auth.me);

async function loadRule() {
  ruleError.value = "";
  try {
    rule.value = await creditApi.rule();
  } catch (e) {
    ruleError.value = e.message || "信用规则加载失败";
  }
}

async function loadLogs(page = pageNum.value) {
  loading.value = true;
  error.value = "";
  try {
    const data = await creditApi.logs({ pageNum: page, pageSize });
    logs.value = data.list || [];
    total.value = data.total || 0;
    pageNum.value = page;
  } catch (e) {
    error.value = e.message || "信用流水加载失败";
  } finally {
    loading.value = false;
  }
}

async function appeal(log) {
  const reason = window.prompt("说明为什么这条扣分需要复核");
  if (!reason || reason.trim().length < 2) return;
  try {
    await userApi.appeal(log.id, reason.trim());
    log.appealed = true;
    toast.success("已提交申诉，处理前原记录保持不变");
  } catch (e) {
    toast.error(e.message || "申诉失败");
  }
}

onMounted(() => {
  auth.fetchMe().catch(() => {});
  loadRule();
  loadLogs(1);
});
</script>

<template>
  <div class="stack">
    <section class="card card-pad">
      <div class="head">
        <h2>信用概览</h2>
        <CreditBadge v-if="me" :level="me.creditLevel" :score="me.creditScore" />
      </div>
      <p class="desc">信用分只通过流水追加，不允许直接修改。低于阈值时发布与报名会被服务端限制。</p>

      <div v-if="ruleError" class="rule-error">{{ ruleError }}</div>
      <div v-else-if="rule" class="rule-grid">
        <div><span>初始分</span><strong class="mono-nums">{{ rule.init }}</strong></div>
        <div><span>完成活动</span><strong class="mono-nums plus">+{{ rule.complete }}</strong></div>
        <div><span>临近取消</span><strong class="mono-nums minus">{{ rule.lateCancel }}</strong></div>
        <div><span>未到场</span><strong class="mono-nums minus">{{ rule.noshow }}</strong></div>
        <div><span>禁止发布</span><strong class="mono-nums">低于 {{ rule.banPublishBelow }}</strong></div>
        <div><span>禁止报名</span><strong class="mono-nums">低于 {{ rule.banEnrollBelow }}</strong></div>
      </div>
    </section>

    <section class="card card-pad">
      <div class="head">
        <h2>信用流水</h2>
        <span class="muted small">共 {{ total }} 条</span>
      </div>

      <LoadingBlock v-if="loading" variant="list" :rows="4" />
      <ErrorBlock v-else-if="error" :message="error" @retry="loadLogs(pageNum)" />
      <template v-else>
        <div class="table-wrap list-wrap">
          <table class="table">
            <thead>
              <tr>
                <th>时间</th>
                <th>变动</th>
                <th>变动后</th>
                <th>原因</th>
                <th></th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="log in logs" :key="log.id">
                <td class="mono-nums">{{ formatDateTime(log.createTime) }}</td>
                <td class="mono-nums" :class="log.changeScore > 0 ? 'plus' : log.changeScore < 0 ? 'minus' : ''">
                  {{ log.changeScore > 0 ? "+" : "" }}{{ log.changeScore }}
                </td>
                <td class="mono-nums">{{ log.afterScore }}</td>
                <td>{{ log.reason }}</td>
                <td class="appeal-cell">
                  <button
                    v-if="log.changeScore < 0 && !log.appealed"
                    class="btn btn-ghost btn-sm"
                    type="button"
                    @click="appeal(log)"
                  >
                    申诉
                  </button>
                </td>
              </tr>
              <tr v-if="!logs.length">
                <td colspan="4" class="empty">还没有信用流水</td>
              </tr>
            </tbody>
          </table>
        </div>
        <Pager :total="total" :page-num="pageNum" :page-size="pageSize" @change="loadLogs" />
      </template>
    </section>
  </div>
</template>

<style scoped>
.appeal-cell {
  width: 72px;
  text-align: right;
}

.stack {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}

.head h2 {
  font-size: 20px;
  font-weight: 600;
}

.desc {
  margin-top: 8px;
  font-size: 13px;
  color: var(--ink-soft);
}

.small {
  font-size: 12px;
}

.rule-grid {
  margin-top: 20px;
  display: grid;
  grid-template-columns: repeat(6, minmax(0, 1fr));
  gap: 12px;
}

.rule-grid div {
  background: #f7f8f9;
  border-radius: var(--radius-sm);
  padding: 12px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.rule-grid span {
  font-size: 12px;
  color: var(--ink-soft);
}

.rule-grid strong {
  font-size: 16px;
  font-weight: 600;
}

.plus {
  color: var(--ok);
}

.minus {
  color: var(--danger);
}

.rule-error {
  margin-top: 16px;
  font-size: 13px;
  color: var(--danger);
}

.list-wrap {
  margin-top: 16px;
}

@media (max-width: 1023px) {
  .rule-grid {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
}

@media (max-width: 767px) {
  .rule-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
