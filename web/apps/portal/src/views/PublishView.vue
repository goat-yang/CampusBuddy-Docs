<script setup>
import { computed, onMounted, reactive, ref } from "vue";
import { RouterLink } from "vue-router";
import { activityApi } from "@shared/api/endpoints.js";
import DateTimeField from "@shared/components/DateTimeField.vue";
import { CAMPUS_LABEL, TYPE_LABEL, parseTime, toApiTime } from "@shared/utils/format.js";
import { TAG_LIBRARY } from "@shared/utils/tags.js";
import { useAuthStore } from "@shared/stores/auth.js";
import { useToastStore } from "@shared/stores/toast.js";

const auth = useAuthStore();
const toast = useToastStore();

const STEPS = [
  { no: 1, title: "类型与标签", desc: "先让人知道这是什么局" },
  { no: 2, title: "时间与地点", desc: "在哪、什么时候" },
  { no: 3, title: "人数与规则", desc: "几个人、要不要确认" },
  { no: 4, title: "说明与图片", desc: "补充细节后提交审核" }
];

const step = ref(1);
const submitting = ref(false);
const uploading = ref(false);
const submitError = ref("");
const result = ref(null);
const errors = reactive({});

const form = reactive({
  title: "",
  type: "",
  tagIds: [],
  campus: "BAOSHAN",
  place: "",
  placeNote: "",
  startInput: "",
  endInput: "",
  deadlineInput: "",
  minNum: 3,
  maxNum: 6,
  needConfirm: false,
  allowWaitlist: true,
  description: "",
  imageUrls: []
});

const current = computed(() => STEPS[step.value - 1]);
const publishBlocked = computed(() => {
  const status = auth.me && auth.me.status;
  return status === "BANNED_PUBLISH" || status === "BANNED_ALL";
});

onMounted(() => {
  auth.fetchMe(true).catch(() => {});
});
const visibleTags = computed(() => TAG_LIBRARY.filter((tag) => tag.category === form.type));
const customName = ref("");
const extraTags = ref([]);
const addingTag = ref(false);

function clearError(key) {
  delete errors[key];
}

function selectType(key) {
  if (form.type === key) return;
  form.type = key;
  clearError("type");
  const allowed = new Set(visibleTags.value.map((tag) => tag.id));
  form.tagIds = form.tagIds.filter((id) => allowed.has(id) || extraTags.value.some((tag) => tag.id === id));
  clearError("tagIds");
}

function toggleTag(id) {
  const index = form.tagIds.indexOf(id);
  if (index >= 0) {
    form.tagIds.splice(index, 1);
  } else if (form.tagIds.length >= 5) {
    errors.tagIds = "最多选择 5 个标签";
    return;
  } else {
    form.tagIds.push(id);
  }
  clearError("tagIds");
}

async function addCustomTag() {
  const name = customName.value.trim();
  if (!name) return;
  clearError("tagIds");
  const known = TAG_LIBRARY.find((tag) => tag.name === name) || extraTags.value.find((tag) => tag.name === name);
  if (known) {
    if (known.category && known.category !== form.type) {
      errors.tagIds = `「${name}」属于${TYPE_LABEL[known.category] || "其他"}，请先切换活动类型`;
      return;
    }
    if (!form.tagIds.includes(known.id)) toggleTag(known.id);
    customName.value = "";
    return;
  }
  if (!/^[\u4e00-\u9fffA-Za-z0-9]{2,8}$/.test(name)) {
    errors.tagIds = "自定义标签需要 2 到 8 个汉字、字母或数字";
    return;
  }
  if (form.tagIds.length >= 5) {
    errors.tagIds = "最多选择 5 个标签";
    return;
  }
  addingTag.value = true;
  try {
    const data = await activityApi.resolveTag(name);
    if (!extraTags.value.some((tag) => tag.id === data.id) && !TAG_LIBRARY.some((tag) => tag.id === data.id)) {
      extraTags.value.push({ id: data.id, name: data.name });
    }
    if (!form.tagIds.includes(data.id)) form.tagIds.push(data.id);
    customName.value = "";
  } catch (e) {
    errors.tagIds = e.message || "自定义标签添加失败";
  } finally {
    addingTag.value = false;
  }
}

function toDate(value) {
  return parseTime(value);
}

function validateStep(no) {
  if (no === 1) {
    const title = form.title.trim();
    if (title.length < 2 || title.length > 40) errors.title = "标题需要 2–40 个字";
    if (!form.type) errors.type = "请先选择活动类型";
    else if (!form.tagIds.length || form.tagIds.length > 5) errors.tagIds = "请选择 1–5 个标签";
    return !errors.title && !errors.type && !errors.tagIds;
  }

  if (no === 2) {
    if (!form.place.trim()) errors.place = "请填写具体地点";
    else if (form.place.trim().length > 40) errors.place = "地点最多 40 个字";
    if (form.placeNote.length > 80) errors.placeNote = "集合说明最多 80 个字";

    const start = toDate(form.startInput);
    const end = toDate(form.endInput);
    const deadline = toDate(form.deadlineInput);
    if (!start) errors.startInput = "请选择开始时间";
    if (!end) errors.endInput = "请选择结束时间";
    if (!deadline) errors.deadlineInput = "请选择报名截止时间";
    if (start && end && end.getTime() <= start.getTime()) errors.endInput = "结束时间需晚于开始时间";
    if (start && start.getTime() < Date.now() + 30 * 60000) errors.startInput = "开始时间需晚于当前时间 30 分钟";
    if (start && deadline && deadline.getTime() > start.getTime()) {
      errors.deadlineInput = "报名截止不能晚于活动开始";
    }
    return !errors.place && !errors.placeNote && !errors.startInput && !errors.endInput && !errors.deadlineInput;
  }

  if (no === 3) {
    const min = Number(form.minNum);
    const max = Number(form.maxNum);
    if (!(max >= 2 && max <= 20)) errors.maxNum = "人数上限需在 2–20 之间";
    if (!(min >= 2)) errors.minNum = "人数下限不能小于 2";
    else if (min > max) errors.minNum = "人数下限不能大于上限";
    return !errors.minNum && !errors.maxNum;
  }

  if (no === 4) {
    if (!form.description.trim()) errors.description = "请填写活动说明，方便同学判断是否适合自己";
    if (form.description.length > 2000) errors.description = "活动说明最多 2000 字";
    if (form.imageUrls.length > 3) errors.imageUrls = "最多 3 张图片";
    return !errors.description && !errors.imageUrls;
  }

  return true;
}

function next() {
  if (!validateStep(step.value)) return;
  if (step.value < 4) step.value += 1;
}

function prev() {
  if (step.value > 1) step.value -= 1;
}

function goStep(no) {
  if (no < step.value) step.value = no;
}

async function onFile(event) {
  const file = event.target.files && event.target.files[0];
  event.target.value = "";
  if (!file) return;
  clearError("imageUrls");
  if (!["image/jpeg", "image/png"].includes(file.type)) {
    errors.imageUrls = "仅支持 jpg 或 png";
    return;
  }
  if (file.size > 8 * 1024 * 1024) {
    errors.imageUrls = "图片不能超过 8MB";
    return;
  }
  if (form.imageUrls.length >= 3) {
    errors.imageUrls = "最多 3 张图片";
    return;
  }
  uploading.value = true;
  try {
    const data = await activityApi.uploadImage(file);
    if (data && data.url) {
      form.imageUrls.push(data.url);
    } else {
      errors.imageUrls = "演示环境未返回图片地址，已跳过该图";
    }
  } catch (e) {
    errors.imageUrls = e.message || "图片上传失败";
  } finally {
    uploading.value = false;
  }
}

function removeImage(index) {
  form.imageUrls.splice(index, 1);
}

async function submit() {
  submitError.value = "";
  for (let no = 1; no <= 4; no += 1) {
    if (!validateStep(no)) {
      step.value = no;
      return;
    }
  }
  submitting.value = true;
  try {
    const data = await activityApi.create({
      title: form.title.trim(),
      type: form.type,
      tagIds: form.tagIds,
      description: form.description.trim(),
      campus: form.campus,
      place: form.place.trim(),
      placeNote: form.placeNote.trim() || null,
      startTime: toApiTime(parseTime(form.startInput)),
      endTime: toApiTime(parseTime(form.endInput)),
      enrollDeadline: toApiTime(parseTime(form.deadlineInput)),
      minNum: Number(form.minNum),
      maxNum: Number(form.maxNum),
      imageUrls: form.imageUrls,
      needConfirm: form.needConfirm,
      allowWaitlist: form.allowWaitlist,
      status: "PENDING"
    });
    result.value = data;
    toast.success("已提交审核");
  } catch (e) {
    submitError.value = e.message || "提交失败，请稍后重试";
    toast.error(submitError.value);
  } finally {
    submitting.value = false;
  }
}

function restart() {
  result.value = null;
  step.value = 1;
  submitError.value = "";
  customName.value = "";
  extraTags.value = [];
  Object.assign(form, {
    title: "",
    type: "",
    tagIds: [],
    campus: "BAOSHAN",
    place: "",
    placeNote: "",
    startInput: "",
    endInput: "",
    deadlineInput: "",
    minNum: 3,
    maxNum: 6,
    needConfirm: false,
    allowWaitlist: true,
    description: "",
    imageUrls: []
  });
}
</script>

<template>
  <div class="container page">
    <template v-if="result">
      <section class="result card card-pad">
        <span class="badge badge-warn">待审核</span>
        <h1>活动已提交，等待运营审核</h1>
        <p>
          审核通过后活动才会进入列表与推荐。审核结果会通过站内消息通知，你可以在「我的发布」中查看状态。
        </p>
        <p class="mono-nums muted">活动编号 {{ result.id }}</p>
        <div class="result-actions">
          <RouterLink to="/me/published" class="btn btn-primary">查看我的发布</RouterLink>
          <button class="btn btn-ghost" type="button" @click="restart">再发一个</button>
        </div>
        <p class="decline">审核在运营后台 /ops/ 完成。通过之前不会出现在公开列表。</p>
      </section>
    </template>

    <template v-else-if="publishBlocked">
      <section class="result card card-pad">
        <h1>账号已被限制发布活动</h1>
        <p>运营管理员限制了这个账号的发布。限制解除后才能再发起活动。</p>
        <RouterLink to="/" class="btn btn-ghost">回首页</RouterLink>
      </section>
    </template>

    <template v-else>
      <header class="head">
        <div>
          <span class="eyebrow">发布活动</span>
          <h1>发起一个搭子局</h1>
          <p class="desc">填写后提交审核，审核通过才会出现在活动列表。提交成功后状态是「待审核」，不是已发布。</p>
        </div>
      </header>

      <div class="layout">
        <aside class="steps card card-pad">
          <button
            v-for="item in STEPS"
            :key="item.no"
            class="step"
            :class="{ 'is-active': step === item.no, 'is-done': step > item.no }"
            type="button"
            :disabled="item.no > step"
            @click="goStep(item.no)"
          >
            <span class="step-no mono-nums">{{ String(item.no).padStart(2, "0") }}</span>
            <span class="step-body">
              <span class="step-title">{{ item.title }}</span>
              <span class="step-desc">{{ item.desc }}</span>
            </span>
          </button>
        </aside>

        <section class="card card-pad form-card">
          <div class="form-head">
            <h2>{{ current.title }}</h2>
            <span class="muted small">第 {{ step }} / 4 步</span>
          </div>

          <div v-if="step === 1" class="form-body">
            <label class="field">
              <span class="field-label">活动标题</span>
              <input
                v-model="form.title"
                class="input"
                :class="{ 'is-error': errors.title }"
                type="text"
                maxlength="40"
                placeholder="例如：今晚宝山操场慢跑 5 公里"
                @input="clearError('title')"
              />
              <span v-if="errors.title" class="field-error">{{ errors.title }}</span>
              <span v-else class="field-hint">2–40 个字，写清时间或地点更容易被选中</span>
            </label>

            <div class="field">
              <span class="field-label">活动类型</span>
              <div class="chip-row">
                <button
                  v-for="(label, key) in TYPE_LABEL"
                  :key="key"
                  class="chip"
                  :class="{ 'is-active': form.type === key }"
                  type="button"
                  @click="selectType(key)"
                >
                  {{ label }}
                </button>
              </div>
              <span v-if="errors.type" class="field-error">{{ errors.type }}</span>
            </div>

            <div v-if="form.type" class="field">
              <span class="field-label">{{ TYPE_LABEL[form.type] }}标签（1–5 个，已选 {{ form.tagIds.length }}）</span>
              <div class="chip-row">
                <button
                  v-for="tag in visibleTags"
                  :key="tag.id"
                  class="chip"
                  :class="{ 'is-active': form.tagIds.includes(tag.id) }"
                  type="button"
                  @click="toggleTag(tag.id)"
                >
                  {{ tag.name }}
                </button>
              </div>
              <div class="custom-tag">
                <span class="field-label">自定义标签</span>
                <div v-if="extraTags.length" class="chip-row">
                  <button
                    v-for="tag in extraTags"
                    :key="tag.id"
                    class="chip"
                    :class="{ 'is-active': form.tagIds.includes(tag.id) }"
                    type="button"
                    @click="toggleTag(tag.id)"
                  >
                    {{ tag.name }}
                  </button>
                </div>
                <div class="custom-row">
                  <input
                    v-model="customName"
                    class="input"
                    type="text"
                    maxlength="8"
                    placeholder="例如：夜跑、拼车"
                    @keyup.enter="addCustomTag"
                  />
                  <button class="btn btn-ghost" type="button" :disabled="addingTag" @click="addCustomTag">
                    {{ addingTag ? "添加中" : "添加" }}
                  </button>
                </div>
                <span class="field-hint">和已有标签重名会直接选中它，推荐照常匹配。全新的名字只显示在活动上，不参与兴趣推荐。</span>
              </div>
              <span v-if="errors.tagIds" class="field-error">{{ errors.tagIds }}</span>
            </div>
          </div>

          <div v-else-if="step === 2" class="form-body">
            <div class="grid-2">
              <label class="field">
                <span class="field-label">校区</span>
                <select v-model="form.campus" class="select">
                  <option v-for="(label, key) in CAMPUS_LABEL" :key="key" :value="key">{{ label }}</option>
                </select>
              </label>
              <label class="field">
                <span class="field-label">具体地点</span>
                <input
                  v-model="form.place"
                  class="input"
                  :class="{ 'is-error': errors.place }"
                  type="text"
                  maxlength="40"
                  placeholder="例如：宝山体育馆 3 号场"
                  @input="clearError('place')"
                />
                <span v-if="errors.place" class="field-error">{{ errors.place }}</span>
              </label>
            </div>

            <label class="field">
              <span class="field-label">集合说明（选填）</span>
              <input
                v-model="form.placeNote"
                class="input"
                :class="{ 'is-error': errors.placeNote }"
                type="text"
                maxlength="80"
                placeholder="例如：看台旗杆下集合，先拉伸 5 分钟"
                @input="clearError('placeNote')"
              />
              <span v-if="errors.placeNote" class="field-error">{{ errors.placeNote }}</span>
            </label>

            <div class="grid-3">
              <label class="field">
                <span class="field-label">开始时间</span>
                <DateTimeField
                  v-model="form.startInput"
                  :invalid="!!errors.startInput"
                  placeholder="请选择开始时间"
                  @update:model-value="clearError('startInput')"
                />
                <span v-if="errors.startInput" class="field-error">{{ errors.startInput }}</span>
              </label>
              <label class="field">
                <span class="field-label">结束时间</span>
                <DateTimeField
                  v-model="form.endInput"
                  :invalid="!!errors.endInput"
                  placeholder="请选择结束时间"
                  @update:model-value="clearError('endInput')"
                />
                <span v-if="errors.endInput" class="field-error">{{ errors.endInput }}</span>
              </label>
              <label class="field">
                <span class="field-label">报名截止</span>
                <DateTimeField
                  v-model="form.deadlineInput"
                  :invalid="!!errors.deadlineInput"
                  placeholder="请选择报名截止时间"
                  @update:model-value="clearError('deadlineInput')"
                />
                <span v-if="errors.deadlineInput" class="field-error">{{ errors.deadlineInput }}</span>
              </label>
            </div>

            <p class="tips">时间规则：开始时间需晚于当前 30 分钟，结束晚于开始，报名截止不晚于开始。</p>
          </div>

          <div v-else-if="step === 3" class="form-body">
            <div class="grid-2">
              <label class="field">
                <span class="field-label">人数上限（含发起人）</span>
                <input
                  v-model.number="form.maxNum"
                  class="input"
                  :class="{ 'is-error': errors.maxNum }"
                  type="number"
                  min="2"
                  max="20"
                  @input="clearError('maxNum')"
                />
                <span v-if="errors.maxNum" class="field-error">{{ errors.maxNum }}</span>
                <span v-else class="field-hint">2–20 人，含你在内</span>
              </label>
              <label class="field">
                <span class="field-label">人数下限（成团总人数，含发起人）</span>
                <input
                  v-model.number="form.minNum"
                  class="input"
                  :class="{ 'is-error': errors.minNum }"
                  type="number"
                  min="2"
                  max="20"
                  @input="clearError('minNum')"
                />
                <span v-if="errors.minNum" class="field-error">{{ errors.minNum }}</span>
                <span v-else class="field-hint">不小于 2，且不大于上限；发布成功即由你占 1 个名额</span>
              </label>
            </div>

            <label class="switch-row">
              <input v-model="form.needConfirm" type="checkbox" />
              <span>
                <strong>报名需要我确认</strong>
                <em>开启后报名先进入待确认，通过前不占名额。</em>
              </span>
            </label>
            <label class="switch-row">
              <input v-model="form.allowWaitlist" type="checkbox" />
              <span>
                <strong>满员后可以候补</strong>
                <em>关闭后名额满了就不能再报名。候补不占名额。</em>
              </span>
            </label>
          </div>

          <div v-else class="form-body">
            <label class="field">
              <span class="field-label">活动说明</span>
              <textarea
                v-model="form.description"
                class="textarea"
                :class="{ 'is-error': errors.description }"
                maxlength="2000"
                placeholder="水平要求、费用分摊、迟到怎么处理，写清楚能减少沟通成本"
                @input="clearError('description')"
              />
              <span v-if="errors.description" class="field-error">{{ errors.description }}</span>
              <span v-else class="field-hint">{{ form.description.length }} / 2000 字，禁止填写联系方式与外部群链接</span>
            </label>

            <div class="field">
              <span class="field-label">活动图片（选填，最多 3 张，jpg/png 且不超过 8MB）</span>
              <div class="upload-row">
                <label class="btn btn-ghost btn-sm upload-btn">
                  {{ uploading ? "上传中" : "选择图片" }}
                  <input type="file" accept="image/jpeg,image/png" :disabled="uploading" @change="onFile" />
                </label>
                <span v-if="errors.imageUrls" class="field-error">{{ errors.imageUrls }}</span>
              </div>
              <ul v-if="form.imageUrls.length" class="image-list">
                <li v-for="(url, index) in form.imageUrls" :key="url">
                  <span class="mono-nums">{{ url }}</span>
                  <button class="btn btn-quiet btn-sm" type="button" @click="removeImage(index)">移除</button>
                </li>
              </ul>
            </div>

            <p v-if="submitError" class="submit-error">{{ submitError }}</p>
          </div>

          <div class="form-foot">
            <button v-if="step > 1" class="btn btn-ghost" type="button" @click="prev">上一步</button>
            <span class="spacer" />
            <button v-if="step < 4" class="btn btn-primary" type="button" @click="next">下一步</button>
            <button v-else class="btn btn-accent" type="button" :disabled="submitting" @click="submit">
              {{ submitting ? "提交中" : "提交审核" }}
            </button>
          </div>
        </section>
      </div>
    </template>
  </div>
</template>

<style scoped>
.head h1 {
  margin-top: 8px;
  font-size: 36px;
  font-weight: 600;
  letter-spacing: -0.02em;
}

.desc {
  margin-top: 8px;
  font-size: 14px;
  color: var(--ink-soft);
  max-width: 640px;
}

.layout {
  margin-top: 28px;
  display: grid;
  grid-template-columns: 280px minmax(0, 1fr);
  gap: 24px;
  align-items: start;
}

.steps {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 12px;
}

.step {
  display: flex;
  gap: 12px;
  align-items: flex-start;
  text-align: left;
  border: 1px solid transparent;
  background: transparent;
  border-radius: var(--radius-sm);
  padding: 12px;
  cursor: pointer;
  color: var(--ink-soft);
}

.step:disabled {
  cursor: default;
  opacity: 0.6;
}

.step.is-active {
  background: #fff;
  border-color: var(--line);
  color: var(--ink);
  box-shadow: var(--shadow);
}

.step.is-done {
  color: var(--ink);
}

.step-no {
  font-size: 12px;
  font-weight: 600;
  color: var(--ink-soft);
}

.step-body {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.step-title {
  font-size: 14px;
  font-weight: 500;
}

.step-desc {
  font-size: 12px;
  color: var(--ink-soft);
}

.form-card {
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.form-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
}

.form-head h2 {
  font-size: 20px;
  font-weight: 600;
}

.form-body {
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.grid-2 {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
}

.grid-3 {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 16px;
}

.tag-group {
  margin-top: 12px;
}

.tag-group h3 {
  margin-bottom: 8px;
  font-size: 13px;
  font-weight: 600;
}

.custom-tag {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin-top: 16px;
}

.custom-row {
  display: flex;
  gap: 8px;
}

.custom-row .input {
  flex: 1;
}

.tips {
  font-size: 12px;
  color: var(--ink-soft);
}

.switch-row + .switch-row {
  margin-top: 10px;
}

.switch-row {
  display: flex;
  gap: 12px;
  align-items: flex-start;
  padding: 16px;
  border: 1px solid var(--line);
  border-radius: var(--radius-md);
  cursor: pointer;
}

.switch-row input {
  margin-top: 4px;
  width: 16px;
  height: 16px;
  accent-color: var(--accent);
}

.switch-row strong {
  display: block;
  font-size: 14px;
  font-weight: 500;
}

.switch-row em {
  font-style: normal;
  font-size: 12px;
  color: var(--ink-soft);
}

.upload-row {
  display: flex;
  align-items: center;
  gap: 12px;
}

.upload-btn {
  position: relative;
  overflow: hidden;
  cursor: pointer;
}

.upload-btn input {
  position: absolute;
  inset: 0;
  opacity: 0;
  cursor: pointer;
}

.image-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.image-list li {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  font-size: 12px;
  color: var(--ink-soft);
  background: #f7f8f9;
  border-radius: var(--radius-sm);
  padding: 6px 10px;
}

.form-foot {
  display: flex;
  align-items: center;
  gap: 12px;
  padding-top: 16px;
  border-top: 1px solid var(--line);
}

.spacer {
  flex: 1;
}

.submit-error {
  font-size: 13px;
  color: var(--danger);
}

.small {
  font-size: 12px;
}

.result {
  max-width: 640px;
  margin: 48px auto;
  display: flex;
  flex-direction: column;
  gap: 14px;
  align-items: flex-start;
}

.result h1 {
  font-size: 26px;
  font-weight: 600;
}

.result p {
  font-size: 14px;
  color: var(--ink-soft);
  line-height: 1.7;
}

.result-actions {
  display: flex;
  gap: 12px;
  flex-wrap: wrap;
}

.decline {
  font-size: 12px;
  color: var(--ink-soft);
}

@media (max-width: 1023px) {
  .layout {
    grid-template-columns: 1fr;
  }

  .steps {
    flex-direction: row;
    overflow-x: auto;
  }

  .step {
    min-width: 160px;
  }

  .grid-3,
  .grid-2 {
    grid-template-columns: 1fr;
  }

  .head h1 {
    font-size: 28px;
  }
}
</style>
