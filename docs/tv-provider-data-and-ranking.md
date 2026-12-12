# 从 Android TV Provider 读取推荐内容：数据、权重与排序规则

> 目标：把这套「系统 TV Provider → 推荐行 → 海报卡片」的数据链路抽出来，方便其他 Launcher 直接复用。
>
> 参考实现（本仓库）：
> - `app/src/main/java/com/lakefront/tvlauncher/data/TvContentRepository.kt`
> - `app/src/main/java/com/lakefront/tvlauncher/logic/TvMapper.kt`
> - `app/src/main/java/com/lakefront/tvlauncher/logic/TvModels.kt`
> - `app/src/main/java/com/lakefront/tvlauncher/logic/GtvLayout.kt`
> - `app/src/main/java/com/lakefront/tvlauncher/ui/HomeScreen.kt`
> - `app/src/main/java/com/lakefront/tvlauncher/ui/FeaturedAppsScreen.kt`

---

## 0. 一分钟接入

1. 依赖 `androidx.tvprovider:tvprovider:1.1.0`
2. Manifest 加 `READ_TV_LISTINGS`（新旧两个名字）和 `<queries><provider android:authorities="android.media.tv" /></queries>`
3. 复制或参考 `TvContentRepository` + `TvMapper` + `TvModels`
4. 后台线程调用 `TvContentRepository.snapshot(load())` 得到 `TvSnapshot`
5. `TvSnapshot.Ready.rows` 就是「标题 + 海报列表」；点击海报用 `Poster.intentUri`
6. 用 `ContentObserver` 监听三张表，防抖刷新

---

## 1. 数据源

系统 TV Provider：

| 项 | 值 |
|---|---|
| Authority | `android.media.tv` |
| AndroidX 封装 | `androidx.tvprovider.media.tv.TvContractCompat` |
| Watch Next 表 | `content://android.media.tv/watch_next_program` |
| Preview 表 | `content://android.media.tv/preview_program` |
| Channel 表 | `content://android.media.tv/channel` |

三张表的分工：

- **Watch Next**：用户「继续观看」和「下一集」。只有真正开始播放过的内容才会带播放进度。
- **Preview Programs**：发布方（Prime Video、YouTube、Disney+ 等）主动推的「发现」内容，按 `channel_id` 分组成行。
- **Channels**：发布方的频道信息，`type = TYPE_PREVIEW` 的频道会显示成首页的一行。

---

## 2. 权限与可见性

### 2.1 Manifest

```xml
<!-- 当前 TV Provider 使用的权限名 -->
<uses-permission android:name="android.permission.READ_TV_LISTINGS" />
<!-- 老 TV Provider 使用的同名权限 -->
<uses-permission android:name="com.android.providers.tv.permission.READ_TV_LISTINGS" />

<queries>
    <!-- Android 11+ 包可见性：不加这一条，resolveContentProvider 会返回 null -->
    <provider android:authorities="android.media.tv" />
    <package android:name="com.android.providers.tv" />
</queries>
```

### 2.2 代码里怎么判断

```kotlin
val granted = TvContentRepository.LISTING_PERMISSIONS.any { name ->
    context.checkSelfPermission(name) == PackageManager.PERMISSION_GRANTED
}

val providerExists = runCatching {
    context.packageManager.resolveContentProvider(TvContractCompat.AUTHORITY, 0)
}.getOrNull() != null
```

> 注意：`acquireUnstableContentProviderClient` 对不存在的 provider 也可能返回客户端，不能用来判断「provider 是否存在」。要用 `resolveContentProvider`。

### 2.3 权限被拒绝

`READ_TV_LISTINGS` 在大多数 TV 固件上是普通权限、默认授予默认 Launcher；但仍然要处理拒绝：

- 查询抛 `SecurityException` → `TvAccess.PermissionDenied`
- 主动申请：`ActivityResultContracts.RequestMultiplePermissions()` 请求 `LISTING_PERMISSIONS`
- 申请结果回来后重新 `refreshTv()`

---

## 3. 查询细节

### 3.1 Watch Next

```kotlin
val uri = TvContractCompat.WatchNextPrograms.CONTENT_URI
val projection = arrayOf(
    BaseColumns._ID,
    "title",
    "poster_art_uri",
    "thumbnail_uri",
    "intent_uri",
    "last_playback_position_millis",
    "duration_millis",
    "package_name",
    "last_engagement_time_utc_millis",
    "browsable",
    "content_id",
    "watch_next_type",
)
```

### 3.2 Preview Programs

```kotlin
val uri = TvContractCompat.PreviewPrograms.CONTENT_URI
val projection = arrayOf(
    BaseColumns._ID,
    "title",
    "poster_art_uri",
    "thumbnail_uri",
    "intent_uri",
    "last_playback_position_millis",
    "duration_millis",
    "package_name",
    "last_engagement_time_utc_millis",
    "browsable",
    "content_id",
    "watch_next_type",
    TvContractCompat.PreviewPrograms.COLUMN_CHANNEL_ID,
    TvContractCompat.PreviewPrograms.COLUMN_WEIGHT,   // ← 权重列
)
```

> 这两张表的查询**不要依赖 selection 参数**。不同 TV Provider 实现对这些表的 selection 支持不一致；本项目统一全量查询后在内存里过滤。

### 3.3 Channels

```kotlin
val uri = TvContractCompat.Channels.CONTENT_URI
val projection = arrayOf(
    BaseColumns._ID,
    TvContractCompat.Channels.COLUMN_DISPLAY_NAME,
    TvContractCompat.Channels.COLUMN_TYPE,
    TvContractCompat.Channels.COLUMN_BROWSABLE,
    TvContractCompat.BaseTvColumns.COLUMN_PACKAGE_NAME,
)
```

### 3.4 投影失败的回退

部分老固件的表缺少某些列。本项目在完整投影查询失败时，会用最小投影再查一次：

```kotlin
arrayOf(BaseColumns._ID, "title", "intent_uri", "poster_art_uri")
```

这样至少能显示标题和海报，而不是整行消失。

---

## 4. 数据模型

```kotlin
data class RawProgram(
    val id: Long,
    val channelId: Long? = null,
    val title: String? = null,
    val posterUri: String? = null,       // poster_art_uri，优先
    val thumbnailUri: String? = null,    // thumbnail_uri，兜底
    val intentUri: String? = null,       // 点击后打开的 Intent URI
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val packageName: String? = null,
    val engagementMs: Long = 0L,         // last_engagement_time_utc_millis
    val weight: Int = 0,                 // PreviewPrograms.COLUMN_WEIGHT
    val browsable: Boolean = true,
    val watchNextType: Int = 0,          // 0 continue, 1 next, 2 new, 3 watchlist
    val contentId: String? = null,
)

data class RawChannel(
    val id: Long,
    val displayName: String? = null,
    val packageName: String? = null,
    val browsable: Boolean = false,
    val type: String? = null,            // "TYPE_PREVIEW" 才会显示成行
)
```

映射后的展示模型：

```kotlin
data class Poster(
    val id: String,                 // "watch:<id>" 或 "prog:<id>"
    val title: String,
    val artUri: String?,            // poster_art_uri 优先，fallback thumbnail_uri
    val intentUri: String?,
    val progress: Float?,           // 0.02..0.98，继续观看进度条
    val detail: String?,            // 时长文案，如 "1 hr 32 min"
)

data class PosterRow(
    val id: String,                 // "watch_next" 或 "channel:<id>"
    val title: String,
    val posters: List<Poster>,
)
```

---

## 5. 清洗与去重

### 5.1 继续观看（Watch Next）

```kotlin
input.watchNext
    .filter { it.browsable }
    .filter { it.watchNextType == 0 || it.watchNextType == 1 }  // continue / next
    .filter { it.positionMs > 0 && it.durationMs > 0 }          // 真正播过
    .sortedWith(compareByDescending<RawProgram> { it.engagementMs }.thenBy { it.id })
    .distinctBy { contentKey(it) }
```

> `watch_next_type = 2 (new)` 或没有播放进度的条目**绝不能**进继续观看，否则会变成「没看过的内容也在这里」。

### 5.2 发现行（Preview Programs）

```kotlin
programsByChannel[channel.id]
    .filter { it.browsable }
    .filter { contentKey(it) !in continueKeys }   // 已在继续观看的不重复
    .sortedWith(
        compareByDescending<RawProgram> { it.weight }
            .thenByDescending { it.engagementMs }
            .thenBy { it.id },
    )
    .distinctBy { contentKey(it) }
```

### 5.3 跨表去重 `contentKey`

同一个标题可能同时出现在 Watch Next 和 Preview 里：

```kotlin
fun contentKey(program: RawProgram): String {
    program.contentId?.trim()?.takeIf { it.isNotEmpty() }?.let { return "id:$it" }
    program.intentUri?.trim()?.takeIf { it.isNotEmpty() }?.let { return "uri:$it" }
    val title = program.title?.trim()?.lowercase().orEmpty()
    return "ttl:${program.packageName.orEmpty()}|$title"
}
```

优先级：`content_id` → `intent_uri` → `包名 + 标题`。

### 5.4 行级过滤

- 频道 `type != TYPE_PREVIEW` → 不显示
- 频道下没有可显示的海报 → 整行不显示
- 所有行都为空 → `TvSnapshot.Unavailable(Empty)`

---

## 6. 权重与排序（核心）

### 6.1 单条 Preview Program 的权重

`PreviewPrograms.COLUMN_WEIGHT` 是发布方声明的优先级，**值越大越靠前**。

排序键（从主到次）：

1. `weight` 降序
2. `last_engagement_time_utc_millis` 降序
3. `_id` 升序（稳定排序）

```kotlin
.sortedWith(
    compareByDescending<RawProgram> { it.weight }
        .thenByDescending { it.engagementMs }
        .thenBy { it.id },
)
```

### 6.2 频道（首页每一行）的权重

一个频道的「权重」= 该频道下所有 program 的 **最大 weight**。

排序键：

1. 频道最大 `weight` 降序
2. `display_name` 升序（忽略大小写）
3. `_id` 升序

```kotlin
.sortedWith(
    compareByDescending<Pair<RawChannel, List<Poster>>> { (channel, _) ->
        (programsByChannel[channel.id] ?: emptyList()).maxOfOrNull { it.weight } ?: 0
    }.thenBy { (channel, _) -> channel.displayName?.lowercase().orEmpty() }
        .thenBy { (channel, _) -> channel.id },
)
```

> 没有发布 weight 的频道 weight 视为 0，会排到有 weight 的频道后面，不会挤掉它们。

### 6.3 Watch Next 的排序

1. `last_engagement_time_utc_millis` 降序（最近看过的靠前）
2. `_id` 升序

### 6.4 首页 App 行的排序

首页「您的应用」行不是 TV Provider 数据，而是本地应用 + 用户 pin：

1. **用户 pin 的应用**（按用户排序，最多 6 个）
2. 不足 6 个时，用**推荐排序**补齐：
   - 推荐顺序来自 `FeaturedAppsScreen` 的固定 featured 列表
   - `homeSuggestionRanks` 把每个包名映射到 featured 列表下标
   - 未在 featured 列表里的应用排到最后（`Int.MAX_VALUE`）
3. 固定入口永远在最后：文件管理器、应用商店、添加、全部应用

```kotlin
private val homeSuggestionRanks = buildMap {
    featured.forEachIndexed { index, app -> app.packages.forEach { put(it, index) } }
}

internal fun homeSuggestionOrder(packageName: String): Int =
    homeSuggestionRanks[packageName] ?: Int.MAX_VALUE
```

`featured` 的固定顺序（下标即权重）：

| 下标 | 应用 |
|---|---|
| 0 | YouTube |
| 1 | Prime Video |
| 2 | Red Bull TV |
| 3 | Max |
| 4 | Disney+ |
| 5 | Facebook |
| 6 | Netflix |
| 7 | Spotify |
| 8 | Instagram |
| 9 | 应用商店（占位） |
| 10 | Clip TV |
| 11 | Skype |

补齐逻辑：

```kotlin
val pins = state.pins.mapNotNull { byKey[it] }
addAll(pins.map { HomeApp("pin:${it.id}", it) })

if (pins.size < 6) {
    val skip = pins.mapTo(mutableSetOf()) { it.packageName }
    state.files.tile?.let { skip.add(it.packageName) }
    state.store.tile?.let { skip.add(it.packageName) }
    addAll(
        state.apps.asSequence()
            .sortedBy { homeSuggestionOrder(it.packageName) }
            .filter { skip.add(it.packageName) }
            .take(6 - pins.size)
            .map { HomeApp("suggested:${it.id}", it) },
    )
}
```

### 6.5 行（Shelf）的纵向顺序

`GtvLayout.shelves` 保留发布方顺序，只把 App 行插到第二位：

```kotlin
fun shelves(posterRows: List<PosterRow>): List<String> =
    posterRows.filter { it.posters.isNotEmpty() }
        .map { it.id }
        .toMutableList()
        .apply { add(if (isEmpty()) 0 else 1, HOME_APPS) }
```

结果示例：

```
[Watch Next]          ← 如果在
[您的应用]            ← 永远插到 index 1
[channel:Prime Video]
[channel:Disney+]
...
```

---

## 7. 刷新与生命周期

监听三张表，任何变化都触发刷新：

```kotlin
private val tvObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
    override fun onChange(selfChange: Boolean) {
        refreshTv()
    }
}

val uris = listOf(
    TvContractCompat.WatchNextPrograms.CONTENT_URI,
    TvContractCompat.PreviewPrograms.CONTENT_URI,
    TvContractCompat.Channels.CONTENT_URI,
)
for (uri in uris) {
    runCatching { resolver.registerContentObserver(uri, true, tvObserver) }
}
```

刷新要防抖，避免发布方一次写入触发多次查询：

```kotlin
fun refreshTv() {
    tvJob?.cancel()
    tvJob = viewModelScope.launch {
        delay(160)
        val snapshot = withContext(Dispatchers.IO) {
            TvContentRepository.snapshot(tvRepo.load())
        }
        // 更新 UI state
    }
}
```

另外：

- `ON_RESUME` 时主动 `refreshTv()`，补齐后台期间漏掉的变化
- 权限申请结果回来时 `refreshTv()`
- 查询是 IO，必须放到 `Dispatchers.IO`
- 临时失败（`TvAccess.Unknown`）且旧数据非空时，**保留旧数据**，不要清空首页

---

## 8. 给其他 Launcher 的接入代码

### 8.1 Gradle

```kotlin
implementation("androidx.tvprovider:tvprovider:1.1.0")
```

### 8.2 Manifest

```xml
<uses-permission android:name="android.permission.READ_TV_LISTINGS" />
<uses-permission android:name="com.android.providers.tv.permission.READ_TV_LISTINGS" />
<uses-permission android:name="android.permission.INTERNET" />

<queries>
    <provider android:authorities="android.media.tv" />
    <package android:name="com.android.providers.tv" />
</queries>
```

### 8.3 读取

```kotlin
val input = withContext(Dispatchers.IO) { repository.load() }
val snapshot = TvContentRepository.snapshot(input)

when (snapshot) {
    is TvSnapshot.Ready -> {
        snapshot.rows.forEach { row ->
            // row.title  → 行标题
            // row.posters → 海报卡片
        }
    }
    is TvSnapshot.Unavailable -> {
        // Empty / PermissionDenied / ProviderMissing / Unknown
    }
}
```

### 8.4 渲染卡片

一张卡片需要：

| 字段 | 用途 |
|---|---|
| `Poster.artUri` | 海报图；`content://` 或 `http(s)://` |
| `Poster.title` | 标题 |
| `Poster.intentUri` | 点击后用 `Intent.parseUri(uri, Intent.URI_INTENT_SCHEME)` 启动 |
| `Poster.progress` | 继续观看进度条（null 不显示） |
| `Poster.detail` | 时长（继续观看） |

```kotlin
val intent = Intent.parseUri(poster.intentUri, Intent.URI_INTENT_SCHEME)
context.startActivity(intent)
```

> `intent_uri` 可能是 `https://`，也可能是 `intent://...#Intent;...;end`。启动前做 `runCatching`，失败时回退到应用商店/对应 App。

### 8.5 观察更新

见第 7 节。一个最小的 Observer 就够了，记得在 `onCleared` / `onDestroy` 反注册。

---

## 9. 异常与状态

`TvAccess` / `TvSnapshot.Unavailable` 四种状态：

| 状态 | 触发条件 | 建议 UI |
|---|---|---|
| `ProviderMissing` | `resolveContentProvider` 找不到 `android.media.tv` | 显示「此设备没有 TV 推荐服务」 |
| `PermissionDenied` | 查询抛 `SecurityException`，且没有任何可读数据 | 显示「需要电视列表权限」+ 申请按钮 |
| `Empty` | provider 正常、有权限，但三张表都没有可显示内容 | 显示「暂无推荐」，保留 App 行 |
| `Unknown` | 其他查询异常 | 保留旧数据，或显示「暂时无法读取」 |

判断 provider 是否存在时，注意区分：

- `Could not find provider` / `Unknown authority` → provider 缺失
- `Unknown URI .../watch_next_program` → provider 存在，但表不存在 → 当作空数据，不要报 provider 缺失

---

## 10. 调试命令

```bash
# 看 provider 是否存在
adb shell content query --uri content://android.media.tv/channel

# 看三张表
adb shell content query --uri content://android.media.tv/watch_next_program
adb shell content query --uri content://android.media.tv/preview_program
adb shell content query --uri content://android.media.tv/channel

# 给测试包授权
adb shell pm grant <package> android.permission.READ_TV_LISTINGS

# 查看权限
adb shell dumpsys package <package> | grep -i READ_TV_LISTINGS
```

如果 `content query` 提示 `Unknown URI`，说明该固件的 provider 没有这张表，按「空数据」处理即可。

---

## 11. 已知坑

1. **Preview channel 的 `browsable` 可能默认是 0**：不要用它过滤频道，本项目只按 `type == TYPE_PREVIEW` 过滤。
2. **不要用 selection**：不同 provider 对 Watch Next / Preview 的 selection 支持不一致，统一内存过滤。
3. **`weight` 默认 0**：没有发布 weight 的内容会排到后面，这是预期行为。
4. **同一个标题跨表重复**：必须用 `contentKey` 去重。
5. **继续观看混入「新内容」**：用 `watchNextType` + `position/duration` 双重过滤。
6. **海报 URL 可能是 http**：需要 `INTERNET` 权限；`content://` 用 ContentResolver 打开。
7. **播放完成的条目**：`position >= duration` 时 `progress = null`，继续观看里应隐藏。
8. **provider 缺失 vs 表缺失**：前者报 `ProviderMissing`，后者当空数据。
9. **不要在每次 `onResume` 都清空旧数据**：先用旧数据渲染，再后台刷新。

---

## 12. 与本项目文件的对应关系

| 内容 | 文件 |
|---|---|
| 三张表查询、权限、provider 检查 | `data/TvContentRepository.kt` |
| 过滤、去重、weight 排序、行标题 | `logic/TvMapper.kt` |
| 数据模型 | `logic/TvModels.kt` |
| Shelf 顺序 / App 行插入位置 | `logic/GtvLayout.kt` |
| 首页 App 行 pin + 推荐排序 | `ui/HomeScreen.kt` |
| Featured 顺序 / `homeSuggestionRanks` | `ui/FeaturedAppsScreen.kt` |
| ContentObserver、防抖刷新、生命周期 | `ui/LauncherViewModel.kt` |

---

## 13. 最小可复用清单

如果只想在新 Launcher 里「拿到数据并显示」，复制这四个文件即可：

1. `TvModels.kt`
2. `TvContentRepository.kt`
3. `TvMapper.kt`
4. `GtvLayout.kt`（可选，只用于行顺序）

然后：

```kotlin
val repo = TvContentRepository(context)
val snapshot = TvContentRepository.snapshot(withContext(Dispatchers.IO) { repo.load() })
```

`TvSnapshot.Ready.rows` 直接就是可渲染的「标题 + 海报」结构，权重和排序已经在这一步完成。
