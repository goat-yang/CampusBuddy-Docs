const $ = id => document.getElementById(id);
const v1 = "/api/v1";
const demo = "/api/local/activity-demo";
const identities = {
  host: ["BDEMOHOST", "发起人"],
  admin: ["BDEMOADMIN", "审核员"],
  lin: ["BDEMOLIN", "林同学"],
  zhou: ["BDEMOZHOU", "周同学"],
  chen: ["BDEMOCHEN", "陈同学"]
};
const session = { users: {}, now: "", records: [], activity: null, approval: null, csv: "", spec: null, operation: null };
const steps = [
  ["创建活动草稿", "发起人在独立演示库创建草稿，查看数据库写入。", async () => {
    const current = await refresh(false);
    const start = await freeStart(current.now, 90);
    const suffix = new Intl.DateTimeFormat("sv-SE", { timeZone: "Asia/Shanghai", timeStyle: "medium" }).format(new Date());
    session.draft = activityExample(current.now, { title: "演示流程 · 操场慢跑 " + suffix,
      startTime: start, endTime: shift(start, 60), enrollDeadline: shift(start, -30) });
    session.activity = (await api("POST", "/activities", "host", session.draft)).id;
    requireValue(session.activity, "没有创建活动");
  }],
  ["组织者编辑活动", "修改草稿标题和集合说明，活动保持 DRAFT。", async () => {
    session.draft.title = session.draft.title.replace("操场慢跑", "西门集合慢跑");
    session.draft.placeNote = "西门签到牌旁集合";
    const result = await api("PUT", activity(), "host", session.draft);
    requireValue(result.status === "DRAFT", "编辑后活动不是草稿");
  }],
  ["提交发布与审核", "发起人提交 PENDING，演示审核员调用真实审核服务推进到 SIGNUP。", async () => {
    await api("PUT", activity(), "host", { ...session.draft, status: "PENDING" });
    const approved = await local("POST", localActivity() + "/approve", "admin");
    requireValue(approved.status === "SIGNUP", "审核后活动没有开放报名");
  }],
  ["普通用户查询活动", "以林同学身份查看公开筛选和活动详情。", async () => {
    await api("GET", "/activities?keyword=" + encodeURIComponent(session.draft.title), "lin");
    requireValue((await api("GET", activity(), "lin")).status === "SIGNUP", "普通用户没有读到报名状态");
  }],
  ["提交报名", "林同学报名占用一席，发起人席位已在审核时计入。", async () => {
    requireValue((await enroll("lin")).status === "APPROVED", "报名未通过");
  }],
  ["重复报名被拦截", "换一个幂等键重新报名，触发真实的重复报名校验。", async () => {
    await api("POST", activity() + "/enroll", "lin", { applyMsg: "再次提交报名" }, 409, 40902);
  }],
  ["报名达到上限", "周同学占最后一席，观察余位变为 0。", async () => {
    requireValue((await enroll("zhou")).remainCount === 0, "活动未达到人数上限");
  }],
  ["满员进入候补", "陈同学收到 WAITLIST，正式报名人数保持为 3。", async () => {
    requireValue((await enroll("chen")).status === "WAITLIST", "候补状态不正确");
  }],
  ["已报名用户取消", "林同学取消时回收名额，同一请求触发候补递补。", async () => {
    const result = await api("DELETE", activity() + "/enroll", "lin");
    requireValue(result.promotedUserId === session.users.chen.id, "取消响应未指向候补用户");
  }],
  ["核验候补自动递补", "读取活动与数据库行，确认候补者已获正式席位。", async () => {
    const detail = await api("GET", activity(), "chen");
    requireValue(detail.myEnrollmentStatus === "APPROVED" && detail.remainCount === 0, "递补后状态或余位不正确");
  }],
  ["组织者查看报名名单", "发起人查看完整名单和林、周、陈的当前状态。", async () => {
    const result = await api("GET", activity() + "/enrollments", "host");
    requireValue(result.list.some(row => row.status === "CANCELED"), "名单未包含取消历史");
  }],
  ["组织者审批报名", "创建需要确认的第二场活动，林同学先进入 APPLYING，发起人再批准。", async record => {
    const now = (await refresh(false)).now;
    const start = await freeStart(now, 420);
    const body = activityExample(now, {
      title: "演示流程 · 需确认的自习", type: "STUDY", tagIds: [3], place: "图书馆",
      needConfirm: true, status: "PENDING", startTime: start, endTime: shift(start, 60),
      enrollDeadline: shift(start, -30)
    });
    session.approval = (await api("POST", "/activities", "host", body)).id;
    await local("POST", localActivity(session.approval) + "/approve", "admin");
    const pending = await enroll("lin", session.approval);
    requireValue(pending.status === "APPLYING", "待审核分支未触发");
    record.before = await snapshot(session.approval);
    const approved = await api("POST", "/enrollments/" + pending.enrollmentId + "/audit", "host", { action: "APPROVE" });
    requireValue(approved.status === "APPROVED", "发起人审批未生效");
    record.activity = session.approval;
  }],
  ["参与者完成签到", "回到主活动。审核员推进本地时钟，发起人签发签到码，陈同学本人签到。", async () => {
    await setPhase("start");
    const signedCode = (await local("POST", localActivity() + "/sign-code", "host")).token;
    requireValue((await api("POST", activity() + "/sign", "chen", { token: signedCode })).signed, "签到失败");
  }],
  ["结束与到场结算", "推进至结束时刻，发起人确认陈同学到场，其余未标记者保持待结算。", async () => {
    await setPhase("end");
    const result = await api("POST", activity() + "/finish", "host", {
      records: [{ userId: session.users.chen.id, present: true }]
    });
    requireValue(result.marked === 1 && result.unsettled > 0, "到场结算状态不符合预期");
  }],
  ["导出报名名单", "发起人通过本地演示入口导出 CSV，名单和活动状态没有写入变化。", async () => {
    session.csv = await local("GET", localActivity() + "/export", "host");
    requireValue(session.csv.startsWith("enrollmentId,"), "未收到 CSV 名单");
    $("download").hidden = false;
  }]
];

let currentRecord = null;
let busy = false;

function requireValue(value, message) {
  if (!value) throw new Error(message);
}

function activity(id = session.activity) { return "/activities/" + id; }
function localActivity(id = session.activity) { return demo + activity(id); }
function enroll(actor, id = session.activity) {
  return api("POST", activity(id) + "/enroll", actor, { applyMsg: "成员 B 业务流程演示" });
}

function shift(localTime, minutes) {
  const utc = new Date(localTime.replace(" ", "T") + "Z");
  return new Date(utc.getTime() + minutes * 60000).toISOString().slice(0, 19).replace("T", " ");
}

function activityExample(now, extra = {}) {
  return {
    title: "演示 · 操场慢跑", type: "SPORT", tagIds: [2], description: "成员 B 本地合成活动",
    campus: "BAOSHAN", place: "田径场", placeNote: "入口集合",
    startTime: shift(now, 90), endTime: shift(now, 150), enrollDeadline: shift(now, 60),
    minNum: 2, maxNum: 3, imageUrls: [], needConfirm: false, status: "DRAFT", ...extra
  };
}

function wallTime() {
  return new Date(Date.now() + 8 * 3600000).toISOString().slice(0, 19).replace("T", " ");
}

async function freeStart(now, offsetMinutes) {
  const owned = await request("GET", v1 + "/users/me/activities?role=published&pageSize=50",
    "host", undefined, { status: 200, code: 0, trace: false });
  const joined = await Promise.all(["lin", "zhou", "chen"].map(actor =>
    request("GET", v1 + "/users/me/activities?role=enrolled&pageSize=50",
      actor, undefined, { status: 200, code: 0, trace: false })));
  const localMillis = time => Date.parse(time.replace(" ", "T") + "Z");
  const occupied = [owned, ...joined].flatMap(result => result.data.list)
    .filter(item => ["SIGNUP", "GROUPED", "ONGOING"].includes(item.status))
    .map(item => localMillis(item.startTime));
  for (let minutes = offsetMinutes; minutes <= 1320; minutes += 60) {
    const start = shift(now, minutes);
    if (!occupied.some(other => Math.abs(other - localMillis(start)) < 3600000)) return start;
  }
  throw new Error("当前演示账号的时间已排满，请从新的独立演示库开始。");
}

function displayData(value) {
  if (value === undefined) return undefined;
  if (value instanceof FormData) return { file: value.get("file")?.name ?? "" };
  if (typeof value !== "object" || value === null) return value;
  return JSON.parse(JSON.stringify(value, (key, data) =>
    /^(password|accessToken|refreshToken|token)$/i.test(key) && data ? "已隐藏" : data));
}

async function request(method, path, actor, payload, options = {}) {
  const headers = new Headers();
  const account = session.users[actor];
  if (account?.token) headers.set("Authorization", "Bearer " + account.token);
  const key = method === "GET" || path === v1 + "/auth/login" ? "" : options.key || crypto.randomUUID();
  if (key) headers.set("Idempotency-Key", key);
  const multipart = payload instanceof FormData;
  if (payload !== undefined && !multipart) headers.set("Content-Type", "application/json");
  const response = await fetch(path, {
    method, headers, cache: "no-store",
    body: payload === undefined || multipart ? payload : JSON.stringify(payload)
  });
  const type = response.headers.get("Content-Type") || "";
  const envelope = type.includes("application/json") ? await response.json() : await response.text();
  const item = {
    actor: identities[actor]?.[1] || "未登录", method, url: path, status: response.status,
    code: envelope?.code, key, body: displayData(payload), response: displayData(envelope)
  };
  if (currentRecord && options.trace !== false) currentRecord.calls.push(item);
  if (options.render) options.render(item);
  if (options.status !== undefined) {
    requireValue(response.status === options.status && (options.code === undefined || envelope?.code === options.code),
      method + " " + path + " 返回 HTTP " + response.status + "，code=" + (envelope?.code ?? "—") +
      (envelope?.message ? "，" + envelope.message : ""));
  }
  return envelope;
}

async function api(method, path, actor, body, status = 200, code = 0) {
  const result = await request(method, v1 + path, actor, body, { status, code });
  return result.data;
}

async function local(method, path, actor, body, trace = true) {
  const result = await request(method, path, actor, body, { status: 200, trace });
  return typeof result === "string" ? result : result.data;
}

async function snapshot(id) {
  return id ? local("GET", localActivity(id) + "/state", "host", undefined, false) : null;
}

async function refresh(show = true) {
  const data = await local("GET", demo + "/session", "host", undefined, false);
  session.now = data.now;
  $("clock").textContent = "演示时钟 · " + data.now;
  if (show) renderSamples(data.samples);
  return data;
}

async function setPhase(phase) {
  const changed = await local("POST", localActivity() + "/clock/" + phase, "admin");
  session.now = changed.now;
  $("clock").textContent = "演示时钟 · " + changed.now;
}

function make(tag, text, css) {
  const node = document.createElement(tag);
  if (text !== undefined) node.textContent = text;
  if (css) node.className = css;
  return node;
}

function table(headings, rows) {
  const outer = make("div", undefined, "table-scroll");
  const grid = make("table");
  const thead = make("thead"), tr = make("tr"), tbody = make("tbody");
  headings.forEach(heading => tr.append(make("th", heading)));
  thead.append(tr);
  rows.forEach(row => {
    const line = make("tr");
    row.forEach(cell => line.append(make("td", String(cell ?? "—"))));
    tbody.append(line);
  });
  grid.append(thead, tbody);
  outer.append(grid);
  return outer;
}

function renderSamples(samples) {
  $("sample-list").replaceChildren(table(
    ["ID", "活动", "类型", "状态", "已报名 / 上限", "候补"],
    samples.map(row => [row.id, row.title, row.type, row.status, row.enroll_num + " / " + row.max_num, row.wait_num])));
}

function pretty(value) { return typeof value === "string" ? value : JSON.stringify(value ?? null, null, 2); }
function renderRequest(item) {
  const node = make("div", undefined, "http-record");
  const status = item.code === undefined ? "" : " · code=" + item.code;
  const meta = make("div", item.actor + " · " + item.method + " " + item.url + " · HTTP " + item.status + status, "http-meta");
  meta.dataset.ok = item.status >= 200 && item.status < 300;
  const data = make("details");
  data.open = true;
  data.append(make("summary", "请求与响应"),
    make("pre", pretty({ headers: item.key ? { "Idempotency-Key": item.key } : {}, body: item.body ?? null })),
    make("pre", pretty(item.response)));
  node.append(meta, data);
  return node;
}

function renderSteps() {
  const selected = session.selected ?? session.records.length;
  $("steps").replaceChildren();
  for (const [index, step] of steps.entries()) {
    const item = make("li");
    const button = make("button", undefined, "step-button");
    const result = session.records[index];
    button.setAttribute("aria-current", String(index === selected));
    button.append(make("span", result?.done ? "✓" : String(index + 1).padStart(2, "0"), "step-number"), make("span", step[0]));
    button.disabled = !result && index !== session.records.length;
    button.addEventListener("click", () => { session.selected = index; renderSteps(); });
    item.append(button);
    $("steps").append(item);
  }
  const record = session.records[selected];
  const step = steps[selected] ?? steps.at(-1);
  $("step-title").textContent = step[0];
  $("step-description").textContent = step[1];
  $("progress").textContent = session.records.filter(record => record?.done).length + " / " + steps.length;
  $("traffic").replaceChildren(...(record?.calls.map(renderRequest) ?? [make("p", "执行步骤后显示 HTTP 状态和完整业务封套。", "empty")]));
  $("db-card").replaceChildren();
  $("db-details").hidden = !record?.after && !record?.before;
  $("db-before").textContent = pretty(record?.before);
  $("db-after").textContent = pretty(record?.after);
  const after = record?.after?.t_activity, before = record?.before?.t_activity;
  $("db-summary").textContent = after ? (!before ? "新增活动 #" + after.id
    : JSON.stringify(record.before) === JSON.stringify(record.after)
      ? "未写入活动、报名或状态历史。"
      : before.title !== after.title ? "活动标题更新为「" + after.title + "」，状态保持 " + after.status
      : before.status + " → " + after.status + "，人数 " + before.enroll_num + " → " + after.enroll_num)
    : "执行步骤后查看活动、报名和状态历史。";
  if (after) {
    $("db-card").append(table(["活动", "状态", "占位", "余位"],
      [[after.title, after.status, after.enroll_num + " / " + after.max_num, after.remain_count]]));
    $("db-card").append(make("h3", "报名记录 · t_signup"),
      table(["姓名", "状态", "签到时间"], record.after.t_signup.map(row => [row.nickname, row.status, row.signed_time])));
    const offset = record.before?.t_activity_transition?.length ?? 0;
    const events = record.after.t_activity_transition.slice(offset);
    if (events.length) $("db-card").append(make("h3", "本步状态变更"),
      table(["原状态", "新状态", "原因"], events.map(row => [row.from_status, row.to_status, row.reason])));
  }
  const ready = Object.keys(session.users).length === Object.keys(identities).length;
  for (const id of ["next", "run-all"]) $(id).disabled = !ready || busy || session.records.filter(r => r?.done).length === steps.length;
  $("new-round").hidden = busy || session.records.length === 0;
}

async function run(all) {
  if (busy) return;
  busy = true;
  renderSteps();
  $("flow-status").textContent = "正在请求本机后端…";
  try {
    do {
      const index = session.records.filter(record => record?.done).length;
      if (index === steps.length) break;
      const record = { before: null, calls: [], after: null, done: false };
      session.records[index] = record;
      session.selected = index;
      currentRecord = record;
      record.before = await snapshot(session.activity);
      await steps[index][2](record);
      record.after = await snapshot(record.activity ?? session.activity);
      record.done = true;
      renderSteps();
    } while (all);
    $("flow-status").textContent = session.records.filter(r => r?.done).length === steps.length
      ? "15 步全部通过，可下载本次演示的 CSV。" : "步骤完成，可继续或回看。";
  } catch (error) {
    $("flow-status").textContent = error.message + "。可回看该步响应和数据库状态。";
    if (currentRecord) {
      try { currentRecord.after = await snapshot(currentRecord.activity ?? session.activity); } catch { }
    }
  } finally {
    currentRecord = null;
    busy = false;
    renderSteps();
  }
}

function resolve(node) {
  if (!node?.$ref?.startsWith("#/")) return node;
  return node.$ref.slice(2).split("/").reduce((value, key) => value?.[key], session.spec);
}

function schemaExample(node, depth = 0) {
  node = resolve(node);
  if (!node || depth > 10) return null;
  if (node.example !== undefined) return node.example;
  if (node.enum?.length) return node.enum[0];
  if (node.default !== undefined) return node.default;
  if (node.allOf) return Object.assign({}, ...node.allOf.map(part => schemaExample(part, depth + 1)));
  if (node.properties) return Object.fromEntries(Object.entries(node.properties)
    .map(([key, value]) => [key, schemaExample(value, depth + 1)]));
  if (node.type === "array") return [];
  if (node.type === "boolean") return false;
  if (node.type === "integer" || node.type === "number") return node.minimum ?? 0;
  if (node.format === "uuid") return "00000000-0000-4000-8000-000000000000";
  return "示例";
}

function loadOperation(item, button) {
  document.querySelectorAll(".op-button").forEach(node => node.setAttribute("aria-current", String(node === button)));
  session.operation = item;
  const { method, path, definition } = item;
  const params = (definition.parameters ?? []).map(resolve).filter(param => param.in !== "header");
  $("operation-title").textContent = method + " " + path;
  $("operation-description").textContent = definition.summary ?? definition.operationId;
  item.fields = params.map(param => {
    const label = make("label", param.name + " · " + param.in + (param.required ? "（必填）" : ""));
    const schema = resolve(param.schema);
    const input = schema?.enum ? document.createElement("select") : document.createElement("input");
    input.required = Boolean(param.required);
    if (schema?.enum) {
      if (!param.required) input.append(new Option("未指定", ""));
      schema.enum.forEach(value => input.append(new Option(value, value)));
    } else if (schema?.type === "integer") {
      input.type = "number";
      if (schema.minimum !== undefined) input.min = schema.minimum;
      if (schema.maximum !== undefined) input.max = schema.maximum;
    }
    input.value = param.in === "path" && session.activity ? String(session.activity) : String(schema?.default ?? "");
    label.append(input);
    return { param, input, label };
  });
  $("parameters").replaceChildren(...item.fields.map(field => field.label));
  const json = definition.requestBody?.content?.["application/json"];
  const schema = resolve(json?.schema);
  const multipart = definition.requestBody?.content?.["multipart/form-data"];
  $("body-group").hidden = !json;
  $("file-group").hidden = !multipart;
  $("file").required = Boolean(multipart);
  $("manual-key").disabled = method === "GET";
  $("request-body").value = json ? pretty(path === "/activities" || (path === "/activities/{id}" && method === "PUT")
    ? activityExample(session.now || wallTime()) : resolve(Object.values(json.examples ?? {})[0])?.value ?? schemaExample(schema)) : "";
  const responseExamples = Object.fromEntries(Object.entries(definition.responses ?? {}).map(([status, node]) => {
    const response = resolve(node);
    const media = response?.content?.["application/json"];
    return [status, { description: response?.description, example: media?.example ?? schemaExample(media?.schema) }];
  }));
  $("schema").textContent = pretty({
    parameters: definition.parameters?.map(resolve), requestBody: definition.requestBody,
    requestSchema: schema, responses: responseExamples
  });
  $("send").disabled = !session.users.host && path !== "/health";
}

async function loadContract() {
  const result = await fetch("./contract.json");
  if (!result.ok) throw new Error("接口定义未加载，检查 B 完整演示配置。");
  session.spec = await result.json();
  const output = $("operations");
  output.replaceChildren();
  const groups = new Map([["活动管理", []], ["报名管理", []]]);
  for (const [path, methods] of Object.entries(session.spec.paths)) {
    for (const [method, definition] of Object.entries(methods)) {
      if (definition["x-owner"] !== "B") continue;
      const activityPath = /enroll|\/sign$|\/finish$/.test(path);
      groups.get(activityPath ? "报名管理" : "活动管理").push({ path, method: method.toUpperCase(), definition });
    }
  }
  let first;
  for (const [label, operations] of groups) {
    output.append(make("h3", label, "group-label"));
    for (const item of operations) {
      const button = make("button", item.method + " " + item.path, "op-button");
      button.type = "button";
      button.addEventListener("click", () => loadOperation(item, button));
      first ??= button;
      output.append(button);
    }
  }
  first?.click();
}

$("login-form").addEventListener("submit", async event => {
  event.preventDefault();
  const submit = event.submitter;
  submit.disabled = true;
  $("login-status").textContent = "正在使用项目登录接口签发五个演示会话…";
  try {
    const entries = await Promise.all(Object.entries(identities).map(async ([alias, [campusId]]) => {
      const result = await request("POST", v1 + "/auth/login", undefined, {
        mode: "CAMPUS_PASSWORD", campusId, password: $("password").value
      }, { status: 200, code: 0, trace: false });
      return [alias, { id: result.data.user.id, token: result.data.accessToken }];
    }));
    session.users = Object.fromEntries(entries);
    await refresh();
    $("password").value = "";
    $("login-status").textContent = "已通过项目登录接口取得 5 个会话。令牌仅保存在当前页面。";
    $("send").disabled = !session.operation;
  } catch (error) {
    session.users = {};
    $("login-status").textContent = error.message;
  } finally {
    submit.disabled = false;
    renderSteps();
  }
});

$("token-form").addEventListener("submit", event => {
  event.preventDefault();
  session.users = { host: { token: $("manual-token").value.trim() } };
  $("manual-token").value = "";
  $("login-status").textContent = "单账号令牌已载入，可以在接口文档与调试中发送请求。";
  $("send").disabled = !session.operation;
  renderSteps();
});

$("try-form").addEventListener("submit", async event => {
  event.preventDefault();
  const item = session.operation;
  if (!item) return;
  const box = $("manual-response");
  $("send").disabled = true;
  try {
    let path = item.path;
    const query = new URLSearchParams();
    for (const { param, input } of item.fields) {
      if (!input.value) continue;
      if (param.in === "path") path = path.replace("{" + param.name + "}", encodeURIComponent(input.value));
      else query.set(param.name, input.value);
    }
    if (query.size) path += "?" + query;
    let body;
    if (!$("file-group").hidden) {
      body = new FormData();
      body.append("file", $("file").files[0]);
    } else if (!$("body-group").hidden) body = JSON.parse($("request-body").value);
    await request(item.method, v1 + path, $("actor").value, body, {
      key: $("manual-key").value.trim(), trace: false, render: record => box.replaceChildren(renderRequest(record))
    });
  } catch (error) {
    box.replaceChildren(make("p", error.message));
  } finally {
    $("send").disabled = false;
  }
});

document.querySelectorAll("[data-view]").forEach(button => {
  button.addEventListener("click", () => {
    const active = button.dataset.view;
    document.querySelectorAll(".view").forEach(view => { view.hidden = view.id !== active; });
    document.querySelectorAll("[data-view]").forEach(tab =>
      tab.setAttribute("aria-pressed", String(tab.dataset.view === active)));
  });
});
$("next").addEventListener("click", () => run(false));
$("run-all").addEventListener("click", () => run(true));
$("new-round").addEventListener("click", () => {
  if (busy) return;
  Object.assign(session, { records: [], selected: 0, activity: null, approval: null, csv: "" });
  $("download").hidden = true;
  $("flow-status").textContent = "已准备新一轮。先前的演示历史仍保存在数据库中。";
  renderSteps();
});
$("refresh-samples").addEventListener("click", () => refresh().catch(error => {
  $("sample-list").replaceChildren(make("p", error.message));
}));
$("download").addEventListener("click", () => {
  const url = URL.createObjectURL(new Blob(["\uFEFF", session.csv], { type: "text/csv;charset=utf-8" }));
  const anchor = document.createElement("a");
  anchor.href = url;
  anchor.download = "activity-" + session.activity + ".csv";
  anchor.click();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
});
Object.entries(identities).forEach(([alias, [, label]]) => $("actor").append(new Option(label, alias)));
renderSteps();
loadContract().catch(error => $("operations").replaceChildren(make("p", error.message)));
