<script setup>
import { RouterLink } from "vue-router";
</script>

<template>
  <footer class="site-foot">
    <div class="container foot-inner">
      <div class="foot-brand">
        <div class="brand-line">
          <span class="dot" />
          <span>CampusBuddy 校园搭子</span>
        </div>
        <p class="decline">演示数据，非真实校园运营结果。页面中的活动、用户与信用分均为虚构。</p>
      </div>

      <div class="foot-col">
        <h4>逛逛</h4>
        <RouterLink to="/activities">全部活动</RouterLink>
        <RouterLink to="/activities?timeRange=tonight">今晚有空</RouterLink>
        <RouterLink to="/publish">发起活动</RouterLink>
      </div>

      <div class="foot-col">
        <h4>我的</h4>
        <RouterLink to="/me/enrollments">我的报名</RouterLink>
        <RouterLink to="/me/published">我的发布</RouterLink>
        <RouterLink to="/me/credit">信用记录</RouterLink>
      </div>

      <div class="foot-col">
        <h4>说明</h4>
        <span>报名是否成功以接口返回为准</span>
        <span>不展示学号与联系方式</span>
        <span>问题可举报，由运营处理</span>
      </div>
    </div>
    <div class="container foot-bottom">
      <span>本站为课程演示项目</span>
      <span>Vue 3 · 无外部图片与字体</span>
    </div>
  </footer>
</template>

<style scoped>
.site-foot {
  border-top: 1px solid var(--line);
  background: #fff;
  padding: 48px 0 24px;
  margin-top: 64px;
}

.foot-inner {
  display: grid;
  grid-template-columns: 1.6fr 1fr 1fr 1.2fr;
  gap: 32px;
}

.brand-line {
  display: flex;
  align-items: center;
  gap: 8px;
  font-weight: 600;
}

.dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: var(--accent);
}

.decline {
  margin-top: 12px;
  font-size: 13px;
  line-height: 1.7;
  color: var(--ink-soft);
  max-width: 320px;
}

.foot-col {
  display: flex;
  flex-direction: column;
  gap: 8px;
  font-size: 13px;
  color: var(--ink-soft);
}

.foot-col h4 {
  font-size: 13px;
  font-weight: 600;
  color: var(--ink);
  margin-bottom: 4px;
}

.foot-col a {
  text-decoration: none;
  color: var(--ink-soft);
}

.foot-col a:hover {
  color: var(--ink);
}

.foot-bottom {
  display: flex;
  justify-content: space-between;
  gap: 16px;
  margin-top: 40px;
  padding-top: 16px;
  border-top: 1px solid var(--line);
  font-size: 12px;
  color: var(--ink-soft);
}

@media (max-width: 1023px) {
  .foot-inner {
    grid-template-columns: 1fr 1fr;
  }
}

@media (max-width: 767px) {
  .foot-inner {
    grid-template-columns: 1fr;
  }

  .foot-bottom {
    flex-direction: column;
    gap: 4px;
  }
}
</style>
