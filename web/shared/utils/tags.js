// 标签 id 与数据库 t_tag 一致。推荐按这个 id 匹配兴趣，不能按页面上的顺序另编一套。

export const TAG_CATEGORY_LABEL = {
  SPORT: "运动",
  MEAL: "拼饭",
  STUDY: "自习",
  TRIP: "出行",
  CONTEST: "竞赛",
  FUN: "娱乐",
  LECTURE: "讲座",
  CLUB: "社团",
  GAME: "游戏",
  MUSIC: "音乐",
  VOLUNTEER: "志愿",
  OTHER: "其他"
};

export const TAG_LIBRARY = [
  { id: 2, name: "跑步", category: "SPORT" },
  { id: 7, name: "篮球", category: "SPORT" },
  { id: 8, name: "羽毛球", category: "SPORT" },
  { id: 11, name: "骑行", category: "SPORT" },
  { id: 13, name: "健身", category: "SPORT" },
  { id: 14, name: "足球", category: "SPORT" },
  { id: 15, name: "乒乓球", category: "SPORT" },
  { id: 16, name: "游泳", category: "SPORT" },
  { id: 17, name: "排球", category: "SPORT" },
  { id: 1, name: "拼饭", category: "MEAL" },
  { id: 18, name: "食堂", category: "MEAL" },
  { id: 19, name: "奶茶", category: "MEAL" },
  { id: 20, name: "火锅", category: "MEAL" },
  { id: 21, name: "早餐", category: "MEAL" },
  { id: 3, name: "自习", category: "STUDY" },
  { id: 9, name: "图书馆", category: "STUDY" },
  { id: 22, name: "考研", category: "STUDY" },
  { id: 23, name: "编程", category: "STUDY" },
  { id: 24, name: "英语角", category: "STUDY" },
  { id: 25, name: "小组讨论", category: "STUDY" },
  { id: 4, name: "出游", category: "TRIP" },
  { id: 26, name: "看展", category: "TRIP" },
  { id: 27, name: "爬山", category: "TRIP" },
  { id: 28, name: "旅游", category: "TRIP" },
  { id: 5, name: "竞赛", category: "CONTEST" },
  { id: 29, name: "数学建模", category: "CONTEST" },
  { id: 30, name: "程序设计", category: "CONTEST" },
  { id: 6, name: "桌游", category: "FUN" },
  { id: 10, name: "电影", category: "FUN" },
  { id: 31, name: "唱歌", category: "FUN" },
  { id: 32, name: "剧本杀", category: "FUN" },
  { id: 33, name: "密室", category: "FUN" },
  { id: 36, name: "学术讲座", category: "LECTURE" },
  { id: 37, name: "分享会", category: "LECTURE" },
  { id: 38, name: "招新", category: "CLUB" },
  { id: 39, name: "例会", category: "CLUB" },
  { id: 40, name: "手游", category: "GAME" },
  { id: 41, name: "主机游戏", category: "GAME" },
  { id: 42, name: "乐队", category: "MUSIC" },
  { id: 43, name: "琴房", category: "MUSIC" },
  { id: 44, name: "校园志愿", category: "VOLUNTEER" },
  { id: 45, name: "支教", category: "VOLUNTEER" },
  { id: 34, name: "摄影", category: "OTHER" },
  { id: 35, name: "舞蹈", category: "OTHER" },
  { id: 12, name: "其他", category: "OTHER" }
];

export function groupTags(library = TAG_LIBRARY) {
  const buckets = new Map(Object.keys(TAG_CATEGORY_LABEL).map((key) => [key, []]));
  library.forEach((tag) => {
    if (!buckets.has(tag.category)) buckets.set(tag.category, []);
    buckets.get(tag.category).push(tag);
  });
  return [...buckets.entries()]
    .filter(([, tags]) => tags.length)
    .map(([key, tags]) => ({ key, name: TAG_CATEGORY_LABEL[key] || key, tags }));
}
