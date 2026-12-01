# Task 56 — 六项连续使用能力（2026-12-01）

本任务将六项追剧优化落到 v0.9.45 候选：多剧“想看”与续看、精确断点和上一集/下一集、黑屏/失败自助处理、同源追更提醒、视频状态备份恢复，以及受限 HTTPS 排行榜快照和离线回退。

实现入口为 `VideoWatchlist.kt`、`VideoLibraryRepository`、`DramaViewModel`、`DramaPlayerScreen`、`LibraryBackupCodec`、`AndroidVideoPersistence` 和 `OnlineRankingRepository`。本地视频状态只保存标题定位、来源/剧集、进度与检查水位，不保存可直接播放的媒体直链或网页正文。在线排行榜在 host/path、大小、schema、字节数和 SHA-256 通过后原子缓存，失败时保留 last-known，首次无缓存使用随包目录。

追更只使用同一确认片源返回的普通数字集数。站点异常、标题不匹配或无法确认时保留上次确认值并显示暂不可确认。播放进度绑定当前播放令牌，旧回调不能覆盖新集或误触发连续播放。第三方 iframe 的内部黑屏和用户鸿蒙、Google Cast、真实电视现场链路仍需单独验收。

云端榜单已独立上线。首次快照于北京时间 2026-12-01 22:28:38 获取，包含 253 部未来 30 天内有排期且存在评分的 TVmaze 剧集。下载的 8,225 bytes 数据 SHA-256 为 `a3c813d783fc13e84ecf9a196805cd676cb4c93fcf59cca5d627697a836cd29f`，与公开清单一致。工作流按日更新，来源及许可见 [云端清单](https://raw.githubusercontent.com/iCarus-Heeya/lovely-camp-releases/ranking-feed/v1/manifest.json) 和 [TVmaze API](https://www.tvmaze.com/api)。综合评分、IMDb 和制作地区筛选沿用随包目录。

构建、签名、设备证据和发布状态由根项目的 `docs/video/task-56-watchlist-playback-backup-20261201.md`、测试矩阵和发布记录登记。

Android `v0.9.45+132` 已作为 GitHub Latest 正式发布。源提交为 `1265ce49a861ef1c2ed96a3b91a5bb5c3d237d30`，注释标签对象为 `bd6f022738c87af58bfae6a415d4c3377690d2e5`。云端构建在压缩资源时内存不足，使用同一标签来源、659 项 JVM 测试无失败的本地签名构件完成等效发布。公网完整 APK 为 102,697,241 bytes，SHA-256 `ec0ca2678adb6f66af5759a50a4a5c87ba99b8ddc93df346e6a1295c8e70b75a`，与更新清单及 GitHub 元数据一致。原签名证书、包版本和 zipalign 已校验。[正式版](https://github.com/iCarus-Heeya/lovely-camp-releases/releases/tag/v0.9.45%2B132)

实际 Latest 响应可让安装版本代码 127、130、131 直接识别 v0.9.45。鸿蒙覆盖安装和第三方站内播放仍待真机验证。
