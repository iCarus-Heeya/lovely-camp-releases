# 同一线路在不同手机上的网页播放失败（本地开发）

**2026-12-29 发布更新**　本文所述修复已包含在 0.10.8（141）。以下未发布描述保留为当时状态，详见[正式发布记录](../releases/v0.10.8.md)。

**2026-12-29 补充**　两台手机均会错时失败，换源和重启手机也无效，隔一段时间自行恢复。后续对照证明，仅在重试时切换 LOAD_NO_CACHE 仍会复用旧脚本。下文描述的是 12 月 28 日阶段性结果，后续处理和真机证据边界见[重启与缓存对照](webview-cache-20261229.md)。

## 现象与证据边界

用户在 Mate 80 上看到“播放器连接失败”，同一 Wi-Fi、同一版本的“小营地”、同一剧集、集数和片源在另一台手机可播放；失败手机反复点“重新播放”仍无法恢复，切换移动数据后也无法播放。截图没有 WebView 的错误码，不能确定该手机遭遇的是域名解析、连接、证书、HTTP 状态、站点响应、缓存或系统 WebView 差异。移动数据也失败降低了单一 Wi-Fi 故障的可能性，但没有排除设备级 DNS、会话或其他原因。

## 可复现的应用缺陷

- 条件：播放器 iframe 与一个非关键子资源同源，子资源地址也包含 `url` 查询参数，该子资源返回 HTTP 404，而 iframe 自身仍可加载。
- 旧行为：错误判断仅核对 iframe 和失败请求的 origin；可选资源因此被当作播放器 iframe 故障，直接显示“播放器连接失败”。
- 回归对照：Android 12 模拟器独立包用本地合成页面和静音视频复现，见 `artifacts/candidates/20261228-cast-fullscreen/tracker-baseline-before-video.png` 与 `tracker-baseline.log`。这证明应用存在同症状误判，但不能证明用户手机就是这一原因。

## 设计与决定

- 网页资源失败时，先沿用现有来源筛选，再读取入口页中 iframe 的 `src`；由应用在本地比较完整 iframe 请求地址，忽略 fragment，排除地址不同的同源图片、统计或脚本请求。不读取跨站 iframe 的 DOM，也不向网页注入失败 URL。WebView 回调不能直接证明一个请求属于哪个 iframe；同一地址被多个元素复用、无关 iframe 自身失败或重定向地址不匹配时，仍可能误判或只能在等待超时后显示通用提示。
- 对确认的入口或 iframe 失败，仅保留阶段、HTTP 状态码、系统网络错误码或证书错误类型；播放器问题提示和“播放帮助”可显示这些分类，用户主动点击时可复制诊断。诊断不保存地址、请求头、Cookie、响应内容或播放凭据。
- 证书错误仍取消连接，不放宽校验。手动重试使用不读缓存的 WebView 模式，不清空 Cookie、其他应用缓存或观看数据；此举不能保证服务器、DNS、证书或账号限制都能恢复。
- 不自动重载已经开始的网页视频，避免无法核实进度时把用户带回开头。

## 测试与交付状态

- `tracker-baseline-before-video.png` 与 `tracker-fixed-before-video.png` 对照：同源可选 404 旧版显示“播放器连接失败”，修复版继续加载；`tracker-fixed-after-video.png` 和 `tracker-fixed.log` 显示合成视频后续出现画面及播放事件。
- `provider404-final.*` 验证真实 iframe 404 仍报告“内嵌播放器 · HTTP 404”；`entry503-final.*` 验证入口 HTTP 503；`dns-final.*` 验证域名解析错误（-2）。`provider404-help.xml` 显示分类诊断和复制入口。未读取或覆盖设备剪贴板，复制动作本身未做端到端验证。
- `provider404-retry.log` 显示首次 `cacheMode=-1`、主动重试 `cacheMode=2`；固定 404 重试后仍失败，测试没有证明真实缓存异常一定能恢复。证书错误取消行为按代码检查及格式化单测核对，未模拟真实证书故障。
- 无测试注入的生产代码 `:app:testDebugUnitTest :app:lintVitalRelease` 通过：833 项、0 失败、0 错误、8 项跳过，日志为 `artifacts/candidates/20261228-cast-fullscreen/playback-production-checks.log`。
- 真实 Mate 80、另一台手机、家庭网络和该剧具体线路均未接入，不将模拟器结果描述为已解决用户手机上的根因。修复尚未发布；云端 Latest 经查询仍为 0.10.7（140）。

平台依据：[Android WebViewClient 文档](https://developer.android.com/reference/android/webkit/WebViewClient)说明 HTTP 和网络错误回调会涵盖 iframe、图片等子资源，证书错误默认取消。
