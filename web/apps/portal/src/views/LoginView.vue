<script setup>
import { computed, onUnmounted, reactive, ref } from "vue";
import { useRoute, useRouter } from "vue-router";
import GradientOrb from "@shared/components/GradientOrb.vue";
import { authApi } from "@shared/api/endpoints.js";
import { codeText } from "@shared/utils/format.js";
import { useAuthStore } from "@shared/stores/auth.js";
import { useToastStore } from "@shared/stores/toast.js";

const route = useRoute();
const router = useRouter();
const auth = useAuthStore();
const toast = useToastStore();

const mode = ref("password");
const form = reactive({ campusId: "", password: "", email: "", otp: "" });
const loading = ref(false);
const sending = ref(false);
const error = ref("");
const otpTip = ref("");
const cooldown = ref(0);
let timer = null;

const isPassword = computed(() => mode.value === "password");
const canSendOtp = computed(
  () => cooldown.value === 0 && !sending.value && /^[A-Za-z0-9]{5,20}$/.test(form.campusId) && /.+@.+\..+/.test(form.email)
);

function enableCooldown(seconds) {
  cooldown.value = seconds;
  if (timer) window.clearInterval(timer);
  timer = window.setInterval(() => {
    cooldown.value -= 1;
    if (cooldown.value <= 0) {
      cooldown.value = 0;
      window.clearInterval(timer);
      timer = null;
    }
  }, 1000);
}

onUnmounted(() => {
  if (timer) window.clearInterval(timer);
});

async function sendOtp() {
  if (!canSendOtp.value) return;
  error.value = "";
  otpTip.value = "";
  sending.value = true;
  try {
    const data = await authApi.sendOtp({
      channel: "EMAIL",
      campusId: form.campusId.trim(),
      email: form.email.trim()
    });
    otpTip.value = `验证码已发到学校邮箱，${data.ttlSec || 300} 秒内有效。`;
    enableCooldown(60);
  } catch (e) {
    error.value = e.message || codeText(e.code);
  } finally {
    sending.value = false;
  }
}

async function submit() {
  error.value = "";
  if (isPassword.value && (!form.campusId.trim() || !form.password)) {
    error.value = "请填写学号与平台密码";
    return;
  }
  if (!isPassword.value && (!form.campusId.trim() || !form.email.trim() || !/^\d{6}$/.test(form.otp))) {
    error.value = "请填写学号、学校邮箱与 6 位验证码";
    return;
  }
  loading.value = true;
  try {
    const payload = isPassword.value
      ? {
          mode: "CAMPUS_PASSWORD",
          campusId: form.campusId.trim(),
          password: form.password
        }
      : {
          mode: "CAMPUS_OTP",
          campusId: form.campusId.trim(),
          email: form.email.trim(),
          otp: form.otp,
          ...(form.password ? { password: form.password } : {})
        };
    await auth.login(payload);
    toast.success("登录成功");
    const redirect = typeof route.query.redirect === "string" ? route.query.redirect : "/";
    router.replace(redirect.startsWith("/") ? redirect : "/");
  } catch (e) {
    error.value = e.message || codeText(e.code);
  } finally {
    loading.value = false;
  }
}
</script>

<template>
  <div class="login-page">
    <div class="login-card">
      <section class="intro">
        <RouterLink to="/" class="brand">
          <span class="dot" />
          CampusBuddy
        </RouterLink>
        <h1>在校园里，<br />找到此刻同行的人。</h1>
        <p class="lead">
          一起跑步、拼饭、自习或去看展。发起一次活动，剩下的事交给搭子们。
        </p>
        <ul class="points">
          <li>按兴趣与时间推荐，也可以自己发起</li>
          <li>发起人可审核报名，满员与冲突由服务端判定</li>
          <li>信用分只追加流水，迟到与爽约会留痕</li>
        </ul>
        <div class="orb-holder">
          <GradientOrb :size="260" />
        </div>
      </section>

      <section class="panel">
        <div class="tabs" role="tablist">
          <button
            class="tab"
            :class="{ 'is-active': isPassword }"
            type="button"
            role="tab"
            :aria-selected="isPassword"
            @click="mode = 'password'; error = ''"
          >
            学号密码
          </button>
          <button
            class="tab"
            :class="{ 'is-active': !isPassword }"
            type="button"
            role="tab"
            :aria-selected="!isPassword"
            @click="mode = 'otp'; error = ''"
          >
            邮箱验证码
          </button>
        </div>

        <form class="form" @submit.prevent="submit">
          <label class="field">
            <span class="field-label">学号</span>
            <input v-model="form.campusId" class="input" type="text" autocomplete="username" placeholder="如 20250001" />
          </label>

          <template v-if="isPassword">
            <label class="field">
              <span class="field-label">平台密码</span>
              <input
                v-model="form.password"
                class="input"
                type="password"
                autocomplete="current-password"
                placeholder="本平台密码，不是学校统一身份密码"
              />
            </label>
            <p class="note">第一次使用请改用邮箱验证码，并在同一页设置 8 到 64 位平台密码。</p>
          </template>

          <template v-else>
            <label class="field">
              <span class="field-label">学校邮箱</span>
              <div class="inline">
                <input v-model="form.email" class="input" type="email" autocomplete="email" placeholder="学号@shu.edu.cn" />
                <button class="btn btn-ghost" type="button" :disabled="!canSendOtp" @click="sendOtp">
                  {{ cooldown > 0 ? `${cooldown}s 后重发` : sending ? "发送中" : "发送验证码" }}
                </button>
              </div>
            </label>
            <label class="field">
              <span class="field-label">验证码</span>
              <input v-model="form.otp" class="input" type="text" inputmode="numeric" maxlength="6" placeholder="6 位数字" />
            </label>
            <label class="field">
              <span class="field-label">首次登录设置平台密码</span>
              <input
                v-model="form.password"
                class="input"
                type="password"
                autocomplete="new-password"
                placeholder="8-64 位，已经设置过可以留空"
              />
            </label>
            <p v-if="otpTip" class="note ok">{{ otpTip }}</p>
          </template>

          <p v-if="error" class="error">{{ error }}</p>

          <button class="btn btn-primary btn-block" type="submit" :disabled="loading">
            {{ loading ? "登录中" : "登录" }}
          </button>
        </form>

        <div class="demo">
          <p class="demo-title">怎么登录</p>
          <p>使用学号和本平台密码。第一次请用学校邮箱收验证码，并设置平台密码。验证码不是固定数字。</p>
          <p>运营后台需要角色为 ADMIN 的账号，从 5174 端口进入。</p>
        </div>

        <p class="decline">这是课程项目。密码只用于本平台，不是学校统一身份认证密码。</p>
      </section>
    </div>
  </div>
</template>

<style scoped>
.login-page {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 32px 24px;
  background: var(--bg);
}

.login-card {
  width: 100%;
  max-width: 1080px;
  display: grid;
  grid-template-columns: 1.05fr 0.95fr;
  background: #fff;
  border: 1px solid var(--line);
  border-radius: 24px;
  overflow: hidden;
  min-height: 620px;
}

.intro {
  position: relative;
  padding: 48px;
  background: linear-gradient(160deg, #ffffff 0%, #f6f7f9 100%);
  border-right: 1px solid var(--line);
  overflow: hidden;
}

.brand {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  font-weight: 700;
  color: var(--ink);
  text-decoration: none;
}

.dot {
  width: 9px;
  height: 9px;
  border-radius: 50%;
  background: var(--accent);
}

h1 {
  margin-top: 40px;
  font-size: 40px;
  line-height: 1.25;
  letter-spacing: -0.02em;
  font-weight: 600;
}

.lead {
  margin-top: 16px;
  max-width: 360px;
  color: var(--ink-soft);
  font-size: 15px;
  line-height: 1.7;
}

.points {
  margin: 28px 0 0;
  padding: 0;
  list-style: none;
  display: flex;
  flex-direction: column;
  gap: 10px;
  font-size: 14px;
  color: var(--muted);
}

.points li {
  position: relative;
  padding-left: 18px;
}

.points li::before {
  content: "";
  position: absolute;
  left: 0;
  top: 10px;
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--accent);
}

.orb-holder {
  position: absolute;
  right: -40px;
  bottom: -30px;
  opacity: 0.9;
  pointer-events: none;
}

.panel {
  padding: 40px 40px 32px;
  display: flex;
  flex-direction: column;
}

.tabs {
  display: flex;
  gap: 4px;
  padding: 4px;
  background: #f3f4f6;
  border-radius: 100px;
}

.tab {
  flex: 1;
  height: 36px;
  border: none;
  border-radius: 100px;
  background: transparent;
  color: var(--ink-soft);
  font-size: 14px;
  cursor: pointer;
}

.tab.is-active {
  background: #fff;
  color: var(--ink);
  box-shadow: var(--shadow);
  font-weight: 500;
}

.form {
  display: flex;
  flex-direction: column;
  gap: 16px;
  margin-top: 28px;
}

.inline {
  display: flex;
  gap: 8px;
}

.inline .input {
  flex: 1;
}

.inline .btn {
  flex-shrink: 0;
  height: 44px;
  font-size: 13px;
}

.note {
  font-size: 12px;
  color: var(--ink-soft);
  line-height: 1.6;
}

.note.ok {
  color: var(--ok);
}

.error {
  font-size: 13px;
  color: var(--danger);
}

.demo {
  margin-top: auto;
  padding: 14px 16px;
  border-radius: var(--radius-md);
  background: #f7f8f9;
  border: 1px dashed var(--line-strong);
  font-size: 12px;
  line-height: 1.8;
  color: var(--ink-soft);
}

.demo-title {
  font-weight: 600;
  color: var(--ink);
  margin-bottom: 2px;
}

.decline {
  margin-top: 12px;
  font-size: 12px;
  color: var(--ink-soft);
}

@media (max-width: 900px) {
  .login-card {
    grid-template-columns: 1fr;
    min-height: 0;
  }

  .intro {
    padding: 32px 24px;
    border-right: none;
    border-bottom: 1px solid var(--line);
  }

  h1 {
    font-size: 30px;
    margin-top: 24px;
  }

  .points,
  .orb-holder {
    display: none;
  }

  .panel {
    padding: 28px 24px;
  }
}
</style>
