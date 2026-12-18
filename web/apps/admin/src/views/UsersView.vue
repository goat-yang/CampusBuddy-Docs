<script setup>
import { onMounted, reactive, ref } from "vue";
import ModalDialog from "@shared/components/ModalDialog.vue";
import LoadingBlock from "@shared/components/LoadingBlock.vue";
import ErrorBlock from "@shared/components/ErrorBlock.vue";
import EmptyState from "@shared/components/EmptyState.vue";
import Pager from "@shared/components/Pager.vue";
import { adminApi } from "@shared/api/endpoints.js";
import {
  CAMPUS_LABEL,
  USER_STATUS_LABEL,
  codeText,
  creditMeta,
  formatDateTime
} from "@shared/utils/format.js";
import { useToastStore } from "@shared/stores/toast.js";

const toast = useToastStore();

const filters = reactive({ nickname: "", college: "", creditMin: "", creditMax: "" });
const list = ref([]);
const total = ref(0);
const pageNum = ref(1);
const pageSize = 10;
const loading = ref(true);
const error = ref("");
const statusBusyId = ref(null);

const adjustTarget = ref(null);
const adjustForm = reactive({ delta: 5, reason: "" });
const adjustBusy = ref(false);
const adjustError = ref("");

const STATUS_OPTIONS = Object.keys(USER_STATUS_LABEL);

async function load(page = pageNum.value) {
  loading.value = true;
  error.value = "";
  try {
    const query = { pageNum: page, pageSize };
    if (filters.nickname.trim()) query.nickname = filters.nickname.trim();
    if (filters.college.trim()) query.college = filters.college.trim();
    if (filters.creditMin !== "") query.creditMin = filters.creditMin;
    if (filters.creditMax !== "") query.creditMax = filters.creditMax;
    const data = await adminApi.users(query);
    list.value = data.list || [];
    total.value = data.total || 0;
    pageNum.value = page;
  } catch (e) {
    error.value = e.message || "用户列表加载失败";
  } finally {
    loading.value = false;
  }
}

function search() {
  load(1);
}

function reset() {
  filters.nickname = "";
  filters.college = "";
  filters.creditMin = "";
  filters.creditMax = "";
  load(1);
}

async function changeRole(user, role) {
  if (statusBusyId.value) return;
  const before = user.role || "USER";
  if (before === role) return;
  statusBusyId.value = user.id;
  user.role = role;
  try {
    await adminApi.setRole(user.id, role);
    toast.success("角色已更新，对方需要重新登录后生效");
  } catch (e) {
    user.role = before;
    toast.error(e.message || "角色更新失败");
  } finally {
    statusBusyId.value = null;
  }
}

async function changeStatus(user, status) {
  if (statusBusyId.value === user.id) return;
  const before = user.status || "NORMAL";
  if (before === status) return;
  user.status = status;
  statusBusyId.value = user.id;
  try {
    await adminApi.setUserStatus(user.id, status);
    toast.success(`已改为「${USER_STATUS_LABEL[status]}」`);
  } catch (e) {
    user.status = before;
    toast.error(e.message || codeText(e.code));
  } finally {
    statusBusyId.value = null;
  }
}

function openAdjust(user) {
  adjustTarget.value = user;
  adjustForm.delta = 5;
  adjustForm.reason = "";
  adjustError.value = "";
}

async function submitAdjust() {
  if (!adjustTarget.value) return;
  const delta = Number(adjustForm.delta);
  if (!Number.isInteger(delta) || delta === 0) {
    adjustError.value = "调分必须是非零整数";
    return;
  }
  if (adjustForm.reason.trim().length < 2) {
    adjustError.value = "请填写调分理由";
    return;
  }
  adjustBusy.value = true;
  adjustError.value = "";
  try {
    await adminApi.adjustCredit(adjustTarget.value.id, delta, adjustForm.reason.trim());
    toast.success("已追加流水");
    adjustTarget.value = null;
    await load();
  } catch (e) {
    adjustError.value = e.message || codeText(e.code);
  } finally {
    adjustBusy.value = false;
  }
}

onMounted(() => load(1));
</script>

<template>
  <div>
    <header class="page-head">
      <div>
        <span class="eyebrow">用户管理</span>
        <h1>用户与信用</h1>
        <p class="desc">这里只列出普通用户，管理员账号不会出现。禁止报名会拦住新的报名，禁止发布会拦住发起活动，全部限制会让对方退出登录并且不能再登入。调分只追加流水，不能直接改分。</p>
      </div>
      <span class="badge">{{ total }} 位用户</span>
    </header>

    <section class="card card-pad filters">
      <div class="grid">
        <label class="field">
          <span class="field-label">昵称</span>
          <input v-model="filters.nickname" class="input" type="text" placeholder="支持模糊匹配" @keyup.enter="search" />
        </label>
        <label class="field">
          <span class="field-label">学院</span>
          <input v-model="filters.college" class="input" type="text" placeholder="例如 计算机" @keyup.enter="search" />
        </label>
        <label class="field">
          <span class="field-label">信用下限</span>
          <input v-model="filters.creditMin" class="input" type="number" min="0" max="100" placeholder="0" />
        </label>
        <label class="field">
          <span class="field-label">信用上限</span>
          <input v-model="filters.creditMax" class="input" type="number" min="0" max="100" placeholder="100" />
        </label>
      </div>
      <div class="filter-foot">
        <button class="btn btn-quiet btn-sm" type="button" @click="reset">重置</button>
        <button class="btn btn-primary btn-sm" type="button" @click="search">查询</button>
      </div>
    </section>

    <LoadingBlock v-if="loading" variant="list" :rows="5" />
    <ErrorBlock v-else-if="error" :message="error" @retry="load(pageNum)" />
    <EmptyState v-else-if="!list.length" title="没有符合条件的用户" desc="试着放宽昵称或信用区间。" />
    <template v-else>
      <div class="table-wrap table-block">
        <table class="table">
          <thead>
            <tr>
              <th>昵称</th>
              <th>学院</th>
              <th>校区</th>
              <th>信用</th>
              <th>状态</th>
              <th>角色</th>
              <th>加入时间</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="user in list" :key="user.id">
              <td>
                <span class="name">{{ user.nickname }}</span>
                <span class="mono-nums muted small">{{ user.campusIdMasked }}</span>
              </td>
              <td>{{ user.college || "未填写" }}</td>
              <td>{{ CAMPUS_LABEL[user.campus] || "待定" }}</td>
              <td>
                <span class="badge" :class="creditMeta(user.creditLevel).tone">
                  {{ user.creditScore }} · {{ creditMeta(user.creditLevel).label }}
                </span>
              </td>
              <td>
                <select
                  class="select select-sm"
                  :value="user.status || 'NORMAL'"
                  :disabled="statusBusyId === user.id"
                  @change="changeStatus(user, $event.target.value)"
                >
                  <option v-for="status in STATUS_OPTIONS" :key="status" :value="status">
                    {{ USER_STATUS_LABEL[status] }}
                  </option>
                </select>
              </td>
              <td>
                <select
                  class="select select-sm"
                  :value="user.role || 'USER'"
                  :disabled="statusBusyId === user.id"
                  @change="changeRole(user, $event.target.value)"
                >
                  <option value="USER">普通用户</option>
                  <option value="CLUB">社团账号</option>
                  <option value="REVIEWER">审核员</option>
                  <option value="SUPER">超级管理员</option>
                </select>
              </td>
              <td class="mono-nums small">{{ formatDateTime(user.createTime) }}</td>
              <td>
                <button class="btn btn-ghost btn-sm" type="button" @click="openAdjust(user)">调分</button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <Pager :total="total" :page-num="pageNum" :page-size="pageSize" @change="load" />
    </template>

    <ModalDialog v-if="adjustTarget" title="信用调分" @close="adjustTarget = null">
      <div class="modal-form">
        <p class="muted small">
          {{ adjustTarget.nickname }} · 当前 {{ adjustTarget.creditScore }} 分。提交后会在信用流水中追加一条记录。
        </p>
        <label class="field">
          <span class="field-label">增量（正数加分，负数扣分）</span>
          <input v-model.number="adjustForm.delta" class="input" type="number" step="1" />
          <span class="field-hint">最终分数会被服务端限制在 0–100 之间</span>
        </label>
        <label class="field">
          <span class="field-label">理由（至少 2 个字）</span>
          <textarea v-model="adjustForm.reason" class="textarea" maxlength="100" placeholder="例如：举报核实后补偿" />
        </label>
        <p v-if="adjustError" class="field-error">{{ adjustError }}</p>
      </div>
      <template #footer>
        <button class="btn btn-ghost" type="button" @click="adjustTarget = null">取消</button>
        <button class="btn btn-primary" type="button" :disabled="adjustBusy" @click="submitAdjust">
          {{ adjustBusy ? "提交中" : "确认调分" }}
        </button>
      </template>
    </ModalDialog>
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
}

.filters {
  margin-bottom: 16px;
}

.grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 16px;
}

.filter-foot {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 16px;
}

.table-block {
  margin-bottom: 8px;
}

.name {
  display: block;
  font-size: 14px;
}

.small {
  font-size: 12px;
}

.select-sm {
  height: 34px;
  width: 130px;
  font-size: 13px;
  padding: 0 8px;
}

.modal-form {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

@media (max-width: 1023px) {
  .grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 767px) {
  .grid {
    grid-template-columns: 1fr;
  }
}
</style>
