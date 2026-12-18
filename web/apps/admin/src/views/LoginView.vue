<script setup>
import { computed, reactive, ref } from "vue";
import { useRoute, useRouter } from "vue-router";
import { useAuthStore } from "@shared/stores/auth.js";
import { useToastStore } from "@shared/stores/toast.js";

const route = useRoute();
const router = useRouter();
const auth = useAuthStore();
const toast = useToastStore();

const form = reactive({ campusId: "", password: "" });
const loading = ref(false);
const error = ref("");
const forbidden = computed(() => route.query.forbidden === "1");

async function submit() {
  error.value = "";
  if (!form.campusId.trim() || !form.password) {
    error.value = "请填写管理员账号与密码";
    return;
  }
  loading.value = true;
  try {
    await auth.login({
      mode: "CAMPUS_PASSWORD",
      campusId: form.campusId.trim(),
      password: form.password
    });
    if (!auth.isAdmin) {
      auth.logout();
      error.value = "该账号不是管理员，请使用运营账号登录";
      return;
    }
    toast.success("已登录运营后台");
    const redirect = typeof route.query.redirect === "string" ? route.query.redirect : "/review";
    router.replace(redirect.startsWith("/") ? redirect : "/review");
  } catch (e) {
    error.value = e.message || "登录失败";
  } finally {
    loading.value = false;
  }
}
</script>

<template>
  <div class="login">
    <section class="brand-side">
      <div class="brand">
        <span class="dot" />
        CampusBuddy
      </div>
      <h1>校园搭子<br />运营后台</h1>
      <p class="lead">活动审核、用户与信用管理、举报处理、推荐参数与数据看板。所有操作都会留下日志。</p>
      <ul>
        <li>审核通过的活动直接进入报名，不存在“已发布”状态</li>
        <li>信用只能通过流水追加，调分需填写理由</li>
        <li>页面数据来自接口，前端不做累加</li>
      </ul>
    </section>

    <section class="form-side">
      <div class="card card-pad form-card">
        <span class="eyebrow">仅限管理员</span>
        <h2>登录运营后台</h2>

        <p v-if="forbidden" class="notice">当前身份不是管理员，请切换账号后重试。</p>

        <form @submit.prevent="submit">
          <label class="field">
            <span class="field-label">管理员账号</span>
            <input v-model="form.campusId" class="input" type="text" autocomplete="username" placeholder="如 admin" />
          </label>
          <label class="field">
            <span class="field-label">密码</span>
            <input
              v-model="form.password"
              class="input"
              type="password"
              autocomplete="current-password"
              placeholder="管理员密码"
            />
          </label>

          <p v-if="error" class="error">{{ error }}</p>

          <button class="btn btn-primary btn-block" type="submit" :disabled="loading">
            {{ loading ? "登录中" : "登录" }}
          </button>
        </form>

        <div class="demo">
          <p>使用角色为 ADMIN 的学号和本平台密码。</p>
          <p>学生账号无法进入后台，服务端会拒绝非 ADMIN 令牌。</p>
        </div>

        <p class="decline">课程项目。后台只接受服务端签发的管理员令牌。</p>
      </div>
    </section>
  </div>
</template>

<style scoped>
.login {
  min-height: 100vh;
  display: grid;
  grid-template-columns: 1fr 1fr;
}

.brand-side {
  background: #111315;
  color: #fff;
  padding: 56px;
  display: flex;
  flex-direction: column;
  justify-content: center;
  gap: 18px;
}

.brand {
  display: flex;
  align-items: center;
  gap: 8px;
  font-weight: 600;
  font-size: 14px;
}

.dot {
  width: 9px;
  height: 9px;
  border-radius: 50%;
  background: var(--accent);
}

.brand-side h1 {
  font-size: 44px;
  line-height: 1.2;
  font-weight: 600;
  letter-spacing: -0.02em;
}

.lead {
  font-size: 15px;
  line-height: 1.8;
  color: rgba(255, 255, 255, 0.66);
  max-width: 420px;
}

.brand-side ul {
  margin: 8px 0 0;
  padding: 0;
  list-style: none;
  display: flex;
  flex-direction: column;
  gap: 8px;
  font-size: 13px;
  color: rgba(255, 255, 255, 0.5);
}

.brand-side li {
  position: relative;
  padding-left: 16px;
}

.brand-side li::before {
  content: "";
  position: absolute;
  left: 0;
  top: 8px;
  width: 5px;
  height: 5px;
  border-radius: 50%;
  background: var(--accent);
}

.form-side {
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 40px 24px;
  background: var(--bg);
}

.form-card {
  width: 100%;
  max-width: 420px;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.form-card h2 {
  font-size: 24px;
  font-weight: 600;
}

form {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.notice {
  font-size: 13px;
  color: var(--warn);
  background: rgba(178, 107, 0, 0.08);
  border-radius: var(--radius-sm);
  padding: 10px 12px;
}

.error {
  font-size: 13px;
  color: var(--danger);
}

.demo {
  border-top: 1px solid var(--line);
  padding-top: 14px;
  font-size: 12px;
  line-height: 1.8;
  color: var(--ink-soft);
}

.decline {
  font-size: 12px;
  color: var(--ink-soft);
}

@media (max-width: 900px) {
  .login {
    grid-template-columns: 1fr;
  }

  .brand-side {
    padding: 32px 24px;
    gap: 12px;
  }

  .brand-side h1 {
    font-size: 30px;
  }

  .brand-side ul,
  .lead {
    display: none;
  }
}
</style>
