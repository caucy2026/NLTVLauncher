# NLTVLauncher UI Mockups · 2026-12-07

静态布局稿（HTML/CSS），用于确定首页信息层级，**未改动 App 代码**。

## 基准方案

**`c.html` — GTV 式：聚合推荐 → 应用 → 频道行 / 最受欢迎**

- 顶部：「为你推荐」混合行，跨频道取 `weight` 最高的内容
- 第二行：应用
- 下面：BrowseHere / RuStore 等频道行、最受欢迎
- 目标：保留 Smart Projector 的四个 tab（我的 / 首页 / 电影 / 视频），去掉独立的「应用」tab；应用入口放到首页，「所有应用」继续保留在「我的」页

## 文件

| 文件 | 说明 |
|---|---|
| `a.html` | 方案 A：三段式，权重内容 → 应用 → 其他 |
| `b.html` | 方案 B：保留大图 Hero，动态行插在 Hero 下方 |
| `c.html` | **基准方案**：GTV 式聚合推荐 |
| `d.html` | 方案 D：电影页风格，Hero → 继续观看（进度）→ 应用 → 最新 |
| `styles.css` | 四个方案共用样式 |
| `assets/` | 从设备和现有截图裁出的海报素材 |
| `screens/` | 四个方案的截图与对比图 |
| `current/` | 当前设备页面截图 |

直接浏览器打开 `c.html` 即可查看基准方案，素材使用相对路径。

## current/ 截图说明

设备：ADT-3，`192.168.1.158:5555`，Android TV。

| 文件 | 页面 |
|---|---|
| `current/my.png` | Smart Projector「我的」 |
| `current/home.png` | Smart Projector「首页」 |
| `current/movies.png` | Smart Projector「电影」 |
| `current/videos.png` | Smart Projector「视频」（Hero 区目前为空/未加载） |
| `current/apps.png` | Smart Projector「应用」（与首页「精选应用」重复，建议去掉该 tab） |
| `current/lake-home.png` | Lake TV 桌面 1.0.15（versionCode 16）实机首页 |
| `current/leanback.png` | Google Leanback Launcher 1.11.2 空推荐态（TvProvider 无 Watch Next 数据） |
| `current/gtv-home.png` | Google TV Launcher（launcherx）首页：Prime Video / 您的应用 / BrowseHere 推荐行 |
| `current/gtv-home-1280x720.png` | 同一张 GTV 首页截图的 1280×720 版本 |
| `current/contact-sheet.jpg` | 以上六页对比图 |

截图左下角的 `V1.0.0.7 仅用于测试 20261013.102502` 是设备测试版水印，不属于 UI。
