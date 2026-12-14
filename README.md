# IMTV · 手机版

面向 **Android 手机 / 平板** 的影视点播客户端，基于 [FongMi/TV](https://github.com/FongMi/TV) 5.8.7 深度定制。沿用成熟的站点 / 爬虫生态与播放内核，把交互重做一遍，专注手机上真正顺手的点播、播放与离线缓存。

> **声明**：本应用不含、不集成、不提供、不存储任何影视资源；界面中的海报、剧照等素材仅用于信息展示。详见文末[免责声明](#免责声明)。

<p align="center">
  <a href="https://github.com/TangKeng/IMTV/releases/latest"><img src="https://img.shields.io/github/v/release/TangKeng/IMTV?label=release&color=f97316" alt="Release"></a>
  <a href="https://github.com/TangKeng/IMTV/releases"><img src="https://img.shields.io/github/downloads/TangKeng/IMTV/total?label=downloads&color=f97316" alt="Downloads"></a>
  <img src="https://img.shields.io/badge/platform-Android%20mobile-2b2b2b" alt="Platform">
  <img src="https://img.shields.io/badge/ABI-arm64--v8a%20%7C%20armeabi--v7a-2b2b2b" alt="ABI">
</p>

**下载**：[最新版本](https://github.com/TangKeng/IMTV/releases/latest)　｜　**包名**：`com.husir.mobile.video`　｜　**交流**：[Telegram · newtv_2](https://t.me/newtv_2)

## Star History

<a href="https://www.star-history.com/?repos=TangKeng%2FIMTV&type=date&legend=top-left">
 <picture>
   <source media="(prefers-color-scheme: dark)" srcset="https://api.star-history.com/chart?repos=TangKeng/IMTV&type=date&theme=dark&legend=top-left" />
   <source media="(prefers-color-scheme: light)" srcset="https://api.star-history.com/chart?repos=TangKeng/IMTV&type=date&legend=top-left" />
   <img alt="Star History Chart" src="https://api.star-history.com/chart?repos=TangKeng/IMTV&type=date&legend=top-left" />
 </picture>
</a>

## 目录

- [特性总览](#特性总览)
- [下载与安装](#下载与安装)
- [点播首页](#点播首页)
- [搜索与详情](#搜索与详情)
- [播放器](#播放器)
- [离线下载](#离线下载)
- [点播地址管理](#点播地址管理)
- [连接与扫码](#连接与扫码)
- [设置](#设置)
- [应用内更新](#应用内更新)
- [构建与发布](#构建与发布)
- [与电视版的关系](#与电视版的关系)
- [致谢](#致谢)
- [免责声明](#免责声明)

## 特性总览

| 模块 | 说明 |
| --- | --- |
| 界面 | 底部双 Tab（点播 / 设置），深色 + 橙色点缀；海报卡片三段式布局，支持小 / 中 / 大 / 特大四档尺寸 |
| 首页 | 「IMTV 精选」横版主视觉 + 「正在热播」，元数据面板展示评分 / 年份 / 类型 / 简介 |
| 点播 | 分类胶囊 + 海报网格，站点就地切换；支持按站点筛选与线路 / 画质切换 |
| 搜索 | 聚合热搜与联想词，搜索历史只记主动搜索 |
| 详情 | TMDB 评分 / 年份 / 类型 / 简介补全，片名优先中文 Logo，支持站内快搜 |
| 播放 | 单一播放引擎；倍速、轨道、缩放、画中画、后台播放、弹幕、ASS/SSA 特效字幕、广告拦截 |
| 离线下载 | 按剧集批量下载，下载中 / 已下载分栏管理，支持暂停 / 继续 / 重试 / 单集与整剧删除、离线播放 |
| 点播地址 | 管理组把点播地址、首页站点、解析打包切换，一键在不同方案间跳转 |
| 连接 | 设备发现与连接、二维码扫码绑定、播放投屏 |
| 数据 | 收藏、最近观看、双向 / 上传 / 下载同步、备份与恢复、定时关闭 |

## 下载与安装

从 [Releases](https://github.com/TangKeng/IMTV/releases/latest) 下载 `mobile-` 开头的安装包：

| 文件 | 适用设备 |
| --- | --- |
| `mobile-arm64_v8a.apk` | 绝大多数现代手机 / 平板（64 位） |
| `mobile-armeabi_v7a.apk` | 老旧 32 位设备 |

直接安装即可，应用内检查更新也只匹配 `mobile-` 前缀的资产，不会误装电视版。最低支持 Android 7.0（API 24）。

## 点播首页

- **主视觉**：「IMTV 精选」横版剧照轮播，点「立即播放」直接开播，「查看详情」进入元数据面板。
- **内容分区**：「正在热播」等分区横向排列，右侧「更多」进入完整列表；返回时列表卷回首列。
- **站点切换**：顶栏站点入口可就地换源，当前站点加粗标记；换源不打断浏览位置。
- **海报卡片**：海报图 → 片名独立行 → 元数据行三段式；聚焦白色描边不框住文字，过长片名才走马灯。

## 搜索与详情

- **热搜与联想**：热搜榜与主视觉共用数据源，12 小时缓存；联想词过期结果自动去重丢弃。
- **搜索历史**：仅主动搜索写入，从「查看详情」直达结果页的关键词不留痕。
- **详情面板**：TMDB 元数据自动补全，多结果优先精确匹配片名；底部提供「快搜片名」直达搜索。
- **选集**：线路 / 画质 / 选集分组展示，提供剧集列表与宫格两种视图。

## 播放器

- **单一播放引擎**：只保留一套播放内核，含解码器预热等加载优化，包体更小、维护面更窄。
- **画面控制**：倍速、轨道选择、双指缩放与画面位移、画中画、全屏切换、后台播放。
- **弹幕**：进度条叠加弹幕热力图，可按片名 / 集数换源匹配；样式、速度、屏蔽单独可调。
- **字幕**：ASS / SSA 特效字幕渲染，外挂字幕可搜索匹配。
- **播放偏好**：广告拦截、自定义 UA、缓冲策略、预加载、自动播放、主题色联动。
- **定时关闭**：5 / 15 / 30 / 60 分钟定时，到点自动停止，可延长 5 分钟。

## 离线下载

面向手机场景做了完整下载管理，顺便解决了离线播放的缓存命中问题：

- **批量下载**：详情页勾选剧集后缓存，支持全选、进度提示与失败原因反馈。
- **两套视图**：下载管理分「下载中」与「已下载」两个标签页；下载中显示排队 / 进度 / 暂停 / 重试，已下载显示集数与占用空间。
- **删除方式**：单集二次确认删除、左滑露出删除按钮、整剧批量删除；任务队列删空后弹窗自动关闭。
- **离线播放**：写入与播放共用同一份 ExoPlayer 缓存，断网也能直接打开已缓存剧集。
- **续传**：缺集时从站点源重新获取完整剧集列表以继续下载。
- **状态保留**：暂停 / 继续 / 全部暂停 / 全部继续，切换页面后状态不丢。

## 点播地址管理

把「点播地址 + 首页站点 + 解析」打包成一个管理组，适合多套源之间快速切换：

- 新增 / 编辑 / 删除管理组，组名唯一，地址支持 `http(s)://`、`file://`、`assets://`。
- 一键切换方案，切换前二次确认；当前方案标记「使用中」。
- 无管理组时从设置入口引导创建；切换入口在无组时给出明确提示。

## 连接与扫码

- **设备连接**：发现同一网络下的设备，选择后建立连接；设备离线时给出提示。
- **扫码**：扫码绑定播放设备，或直接扫描影视二维码。
- **投屏**：播放页可将当前内容推送到已连接设备。

## 设置

- **内容**：主题配色（关闭 / 自动 / 自定义）、语言、海报尺寸、无痕模式。
- **播放**：播放器设置、弹幕设置、解码设置、预加载设置。
- **数据**：缓存清理、备份与恢复、同步模式（双向 / 上传 / 下载）。
- **通用**：DoH 选择、点播地址管理组入口、缓存管理、版本更新。
- **关于**：当前版本号与免责声明入口。

## 应用内更新

设置页点版本号进入更新检查，流程直接读取本仓库的 [Releases](https://github.com/TangKeng/IMTV/releases)：

- 只取 `mobile-<abi>.apk` 资产，按 flavor 与 ABI 精确匹配，不会下载电视版。
- 比较 tag 版本号：`<上游版本>.IMTV.<日期>.<时间>`（北京时间），时间戳秒级单调递增，避免构建批次倒挂。
- 兼容历史 `NewTV2` 标识的 tag，老版本也能比对出新版本。
- 更新说明按「手机版 / 电视版」分段提取，手机上只显示手机版那段。

## 构建与发布

- **触发方式**：在 GitHub Actions 页面手动运行（workflow_dispatch），或通过 `repository_dispatch` 的 `build-release` 事件触发；**不是** push 自动发布。手动运行时可用 `target` 参数选择发布范围。
- **发布目标**：`all`（默认，手机 + 电视）、`mobile`（仅手机版）、`leanback`（仅电视版）三选一，只构建并发布所选端的 APK；`repository_dispatch` 可在 `client_payload` 里带 `target` 字段。
- **构建产物**：按目标各产出 `arm64-v8a`、`armeabi-v7a` 两个架构的 APK。
- **版本号**：`<上游版本>.IMTV.<日期>.<时间>`，CI 按北京时间生成，便于区分构建批次。
- **签名**：`keystore/release.jks` 配合仓库 Secrets 中的签名密码，本地 `local.properties` 需提供同名键。
- **符号表**：两份 mapping.txt 经 gzip 后作为 Release 资产随包上传，便于崩溃栈还原。

本地构建手机版：

```bash
./gradlew :app:assembleMobileDebug
# 正式签名包
./gradlew :app:assembleMobileRelease -PappVersionName=5.8.7.IMTV.20261214.093000 -PappVersionCode=123456
```

## 与电视版的关系

同一仓库通过 product flavor 产出两个应用，包名不同，可在同一设备同时安装、互不覆盖：

| 版本 | flavor | 包名 | 资产前缀 |
| --- | --- | --- | --- |
| 手机版 | `mobile` | `com.husir.mobile.video` | `mobile-` |
| 电视版 | `leanback` | `com.husir.tv.video` | `leanback-` |

本 README 聚焦手机版；电视版按遥控器场景单独设计，界面与交互不同。

## 致谢

- 上游项目：[FongMi/TV](https://github.com/FongMi/TV) —— 浏览、播放、投屏、互通、爬虫生态等基础能力均源于此。
- 爬虫开发参考：[CatVodSpider](https://github.com/FongMi/CatVodSpider)（Java / Python / QuickJS 示例）。
- 影视元数据：[TMDB](https://www.themoviedb.org/)。

> 本项目仅供学习交流，请勿用于商业用途。

## 免责声明

1. **不含任何影视资源**：本项目（下称"本应用"）是一款开源播放器客户端。本应用本身**不包含、不集成、不提供、不存储、不分发任何影视资源**（包括但不限于电影、电视剧、综艺、动漫等视频文件、音频、字幕，以及其直链、种子或下载地址）。

2. **内容来自用户自行配置的第三方接口**：本应用中呈现的一切可播放内容，均来自使用者自行添加的第三方站点接口（爬虫规则）所返回的数据，其合法性、准确性、完整性均与本应用无关。使用者应自行确保其配置与使用行为符合所在地区法律法规，由此产生的一切法律责任由使用者自行承担。

3. **展示素材仅作信息介绍**：应用界面中展示的海报、剧照、片名 Logo 等图片素材，来自公开的影视资料接口（如 TMDB），**仅用于内容识别与信息介绍，不涉及任何影视资源的存储、分发或播放**；相关素材的著作权归其原始权利人所有。

4. **仅供学习交流**：本项目仅供个人学习、研究与技术交流使用，严禁用于任何商业用途。

5. **侵权请联系删除**：若本项目（包括文档、截图及界面中展示的素材）侵害了您的合法权益，请通过 [GitHub Issues](https://github.com/TangKeng/IMTV/issues) 联系我们并提供权属证明，经核实后我们将立即删除相关内容。

6. **责任限制**：本项目按"现状"提供，不对内容的合法性、准确性、完整性作任何明示或默示的保证。下载、安装或使用本项目即视为已阅读、理解并同意本声明全部条款。
