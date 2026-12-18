<script setup>
import { onMounted, reactive, ref } from "vue";
import ErrorBlock from "@shared/components/ErrorBlock.vue";
import LoadingBlock from "@shared/components/LoadingBlock.vue";
import { userApi } from "@shared/api/endpoints.js";
import { CAMPUS_LABEL } from "@shared/utils/format.js";
import { useAuthStore } from "@shared/stores/auth.js";
import { useToastStore } from "@shared/stores/toast.js";

const auth = useAuthStore();
const toast = useToastStore();

const loading = ref(true);
const error = ref("");
const saving = ref(false);
const formError = ref("");

const form = reactive({
  nickname: "",
  avatar: null,
  college: "",
  grade: "",
  major: "",
  campus: "BAOSHAN",
  bio: ""
});
const masked = reactive({ campusIdMasked: "", emailMasked: "" });

function fill(me) {
  form.nickname = me.nickname || "";
  form.avatar = me.avatar || null;
  form.college = me.college || "";
  form.grade = me.grade || "";
  form.major = me.major || "";
  form.campus = me.campus || "BAOSHAN";
  form.bio = me.bio || "";
  masked.campusIdMasked = me.campusIdMasked || "";
  masked.emailMasked = me.emailMasked || "";
}

async function load() {
  loading.value = true;
  error.value = "";
  try {
    const me = await auth.fetchMe(true);
    if (me) fill(me);
  } catch (e) {
    error.value = e.message || "资料加载失败";
  } finally {
    loading.value = false;
  }
}

async function save() {
  formError.value = "";
  if (!form.nickname.trim()) {
    formError.value = "昵称不能为空";
    return;
  }
  if (form.nickname.trim().length > 20) {
    formError.value = "昵称最多 20 个字";
    return;
  }
  saving.value = true;
  try {
    const me = await userApi.updateMe({
      nickname: form.nickname.trim(),
      avatar: form.avatar || null,
      college: form.college.trim() || null,
      grade: form.grade.trim() || null,
      major: form.major.trim() || null,
      campus: form.campus,
      bio: form.bio.trim() || null
    });
    auth.me = me;
    fill(me);
    toast.success("资料已保存");
  } catch (e) {
    formError.value = e.message || "保存失败";
  } finally {
    saving.value = false;
  }
}

async function toggleDeletion() {
  const pending = auth.me && auth.me.deleteRequestTime;
  const text = pending
    ? "取消注销申请？"
    : "申请注销后有 15 日冷静期，到期才会停用账号。现在提交吗？";
  if (!window.confirm(text)) return;
  try {
    const me = pending ? await userApi.cancelDeletion() : await userApi.requestDeletion();
    auth.me = me;
    toast.success(pending ? "已取消注销" : "已提交注销申请");
  } catch (e) {
    toast.error(e.message || "操作失败");
  }
}

onMounted(load);
</script>

<template>
  <div class="card card-pad">
    <div class="head">
      <h2>我的资料</h2>
      <span class="muted small">公开主页只展示昵称、学院与信用档</span>
    </div>

    <LoadingBlock v-if="loading" variant="list" :rows="4" />
    <ErrorBlock v-else-if="error" :message="error" @retry="load" />

    <form v-else class="form" @submit.prevent="save">
      <div class="grid-2">
        <label class="field">
          <span class="field-label">昵称</span>
          <input v-model="form.nickname" class="input" type="text" maxlength="20" />
        </label>
        <label class="field">
          <span class="field-label">学院</span>
          <input v-model="form.college" class="input" type="text" maxlength="30" placeholder="如 计算机工程与科学学院" />
        </label>
        <label class="field">
          <span class="field-label">年级</span>
          <input v-model="form.grade" class="input" type="text" maxlength="10" placeholder="如 2024 级" />
        </label>
        <label class="field">
          <span class="field-label">专业</span>
          <input v-model="form.major" class="input" type="text" maxlength="30" placeholder="如 计算机科学与技术" />
        </label>
        <label class="field">
          <span class="field-label">常用校区</span>
          <select v-model="form.campus" class="select">
            <option v-for="(label, key) in CAMPUS_LABEL" :key="key" :value="key">{{ label }}</option>
          </select>
        </label>
        <div class="field">
          <span class="field-label">学号与邮箱</span>
          <div class="readonly mono-nums">
            {{ masked.campusIdMasked || "未绑定" }} · {{ masked.emailMasked || "未绑定" }}
          </div>
          <span class="field-hint">为保护隐私，页面不回显完整学号与邮箱</span>
        </div>
      </div>

      <label class="field">
        <span class="field-label">一句话介绍</span>
        <textarea v-model="form.bio" class="textarea" maxlength="120" placeholder="例如：大二，喜欢跑步和羽毛球，习惯提前十分钟到" />
      </label>

      <p v-if="formError" class="field-error">{{ formError }}</p>

      <div class="foot">
        <button class="btn btn-primary" type="submit" :disabled="saving">{{ saving ? "保存中" : "保存资料" }}</button>
      </div>
    </form>
  </div>

  <section v-if="!loading && !error" class="card card-pad danger-card">
    <div class="head">
      <h2>注销账号</h2>
    </div>
    <p v-if="auth.me && auth.me.deleteRequestTime" class="desc">
      已申请注销，15 日后生效。申请时间 {{ auth.me.deleteRequestTime }}。在此之前可以取消，账号仍可正常使用。
    </p>
    <p v-else class="desc">提交后有 15 日冷静期。到期才会停用，期间可以取消。信用流水和报名记录会保留。</p>
    <button class="btn btn-ghost" type="button" @click="toggleDeletion">
      {{ auth.me && auth.me.deleteRequestTime ? "取消注销" : "申请注销" }}
    </button>
  </section>
</template>

<style scoped>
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

.danger-card {
  margin-top: 16px;
}

.danger-card .desc {
  margin: 8px 0 16px;
  font-size: 13px;
  color: var(--ink-soft);
  line-height: 1.7;
}

.small {
  font-size: 12px;
}

.form {
  margin-top: 20px;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.grid-2 {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
}

.readonly {
  height: 44px;
  display: flex;
  align-items: center;
  padding: 0 14px;
  border-radius: var(--radius-sm);
  border: 1px dashed var(--line-strong);
  background: #f7f8f9;
  font-size: 14px;
  color: var(--ink-soft);
}

.foot {
  display: flex;
  justify-content: flex-end;
}

@media (max-width: 767px) {
  .grid-2 {
    grid-template-columns: 1fr;
  }
}
</style>
