# NLTVLauncher GTV 双页版

这版以 `docs/ui-mockups/GTV-Home-TV-Banners-Clean-Nav.png` 和 `GTV-Apps-Featured-12-Clean-Nav.png` 为准，不是五页方案。深色顶栏只有「首页 / 应用」。左右移动焦点，OK 切页；下键进入页面，页面记住最后浏览位置。

- **首页**：第一条实际内容栏 → 您的应用 → 其余实际内容栏。沿用本机 TvProvider 对调用方可见的数据，不复制 GTV 官方推荐，也不塞示意海报。空状态只有左侧提示和底部应用。应用优先使用 Activity / 应用声明的横幅；缺失时用整块圆角底板和居中的原图标，不拉伸。固定应用优先，未填满时补少量已安装应用。
- **应用**：商店入口和原图顺序的两排 12 个精选位。已安装则打开应用；未安装则尝试交给商店搜索（不自动安装）；没有匹配的商店搜索入口则沿用商店处理。右上角图片图标直接打开壁纸选择，设置保留系统设置和蓝牙入口。
- **交互**：主页用带稳定键的 LazyColumn / LazyRow，应用页只有两排固定卡片；焦点直接画描边，不再给这些新卡片做放大或海报淡入。横幅后台加载且有独立 4 MB 缓存。换 Tab 本身不读应用包、TV 内容或壁纸；刷新、资源解码和返回恢复分开。

## 复现验证

```sh
bash ./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
adb -s emulator-5554 install -r app/build/outputs/apk/debug/app-debug.apk
python3 tools/gtv_dpad_smoke.py --serial emulator-5554 --metrics gtv-framestats.txt
```

脚本只允许在**可重置的 TV 模拟器**运行，会清空本应用数据。无兼容 TvProvider 的镜像可传 `--skip-provider` 先测空首页和切页。带数据测试用 Debug 写入器在本应用名下写入两个本地测试栏，每栏 24 张，结束清理。不会假装它们来自 Prime Video、BrowseHere 或其他应用。

实机建议：在同一台投影仪、同一分辨率、相同已安装应用/推荐数据上各跑原版和改版。先预热一次，每次采样前运行 `adb shell dumpsys gfxinfo com.lakefront.tvlauncher reset`。至少测首页应用条左右各 20 次、连续换页 30 次、首行与次行上下、打开应用返回、推荐下架后焦点回退、长按和 USB 热插拔。用 `adb shell dumpsys gfxinfo com.lakefront.tvlauncher framestats` 保存样本并比较相同路径的 P50/P95、掉帧比例和焦点是否按预期落点。模拟器的帧时间不能替代同型号实机数据。
