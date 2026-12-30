<div align="center">

<img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" alt="MistNote Logo" width="112" />

# MistNote

**为手机而生的所见即所得 Markdown 与数学公式笔记。**<br />
轻如雾，快如风。所见即所得，指尖成稿。

[下载 Releases](https://github.com/EternalMistdream/MistNote/releases) · [核心特性](#-核心特性) · [界面预览](#-界面预览) · [数据存储](#-本地数据存储与隐私) · [从源码构建](#-从源码构建)

[![Release](https://img.shields.io/github/v/release/EternalMistdream/MistNote?label=release&color=2b90d9)](https://github.com/EternalMistdream/MistNote/releases)
[![License](https://img.shields.io/badge/license-MIT-eab308)](LICENSE)
[![Android](https://img.shields.io/badge/Android-8.0%2B-3ddc84?logo=android&logoColor=white)](https://github.com/EternalMistdream/MistNote/releases)
[![APK Size](https://img.shields.io/badge/APK-~1.8%20MB-f472b6)](https://github.com/EternalMistdream/MistNote/releases)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-7c3aed)](https://developer.android.com/compose)

<br />

<table>
  <tr>
    <td align="center" width="25%"><img src="docs/images/reader_typora.jpg" alt="阅读视图与实时排版" /><br /><sub><b>类 Typora 阅读排版</b></sub></td>
    <td align="center" width="25%"><img src="docs/images/editor_typora.jpg" alt="编辑态与上下悬浮控件岛" /><br /><sub><b>编辑态与悬浮控件岛</b></sub></td>
    <td align="center" width="25%"><img src="docs/images/math_editor.jpg" alt="可视化结构化公式编辑器" /><br /><sub><b>可视化公式编辑器</b></sub></td>
    <td align="center" width="25%"><img src="docs/images/shelf_dark_teal.jpg" alt="MD3 深色动态取色书架" /><br /><sub><b>MD3 深色与分册书架</b></sub></td>
  </tr>
</table>
</div>

---

> [!IMPORTANT]
> **项目维护公告**
>
> 感谢各位用户与开发者一直以来的关注、使用与支持。
>
> 因个人精力有限，目前已无力继续承担 MistNote 的日常维护与后续更新工作，故本项目即日起停止积极维护。仓库源代码与既有发布版本将继续保留，欢迎在遵循 [MIT License](LICENSE) 的前提下继续使用、研究，或自行 Fork 延续维护。
>
> 由此带来不便，谨表诚挚歉意，并衷心感谢大家的理解与陪伴。

---

## ✨ 核心特性

### 🪶 极致轻量化与原生流畅体验
- **轻量紧凑**：开启 R8 混淆与资源裁剪，保持极小的安装包体积与低内存占用。
- **核心纯原生驱动**：阅读视图、Typora 风格实时编辑器与数学公式排版引擎均基于 **Kotlin + Jetpack Compose** 原生实现，零臃肿跨端运行时开销；内置物理阻尼抽屉与弹性下拉刷新，滚动与交互跟手顺滑。
- **默认纯本地零流量**：默认不上传任何内容，全程离线运行；开启 WebDAV 后仅按需同步已绑定的分册仓库，无广告、无账号强制绑定。

### 📝 无限接近 Typora 的实时预览与高效编辑
- **阅读编辑分离**：默认以纯净阅读视图打开笔记，隐藏工具栏与输入法防止误触；阅读态支持直接勾选待办清单并自动保存，提供含首顺位一级标题在内的完整文档大纲与页内正则搜索。
- **双击 / 长按秒切编辑**：随时切入实时编辑态；退出编辑返回阅读视图时自动平滑滚动居中至最后编辑行；支持实时渲染与 Markdown 源码双模式，实时模式粘贴多行 Markdown 自动按源码解析。
- **显式跨块多选与拖拽重排**：支持通过顶部菜单或选字胶囊显式进入跨段多选模式（含标题与非连续点选/拖动扫选，编辑态零手势冲突）；长按已选中的正文段落（段落、表格、图片、代码块等）可直接上下拖拽调整顺序（多选支持整体移动、边缘自动滚动与一键撤销），并在全模式下自动保持光标始终位于上下控件岛之间。
- **系统 `.md` 原位编辑与相对图片兼容**：支持作为系统 Markdown 编辑器直接打开/编辑本地 `.md` 与 `.markdown` 文件（默认与书架及 WebDAV 隔离，支持一键「导入到书架」或「另存为」）；支持 `./`、`../`、`%20` 编码、`<...>` 包裹路径及 Obsidian WikiLink 图片语法（`![[...]]`、`![[...|width]]`），开启一次本地文件读取权限即可在预览、全屏看图及 HTML/PDF 导出中自动解析相对路径图片。
- **上下悬浮控件岛**：覆盖撤销/重做、标题层级、列表、待办、引用、行内格式与 **12 类快捷插入面板**；支持自适应表格、Alert 提示块、脚注、图片裁切与拍摄原图自动清缓存。
- **代码高亮与 Mermaid 图表**：代码块支持下拉菜单与自定义语言输入（含语法高亮与行号）；支持 **Mermaid** 图表语法渲染与全屏缩放预览。

### ∑ 可视化结构化数学公式编辑
- **Desmos 风格填空面板**：点击任意行内公式或独立公式块即可唤起可视化公式编辑器，内置分式、根号、上下标、微积分、极限、求和连乘、矩阵、分段函数与复数/点导数（`\cdot`、`\ddot`、`\vdot`）及独立除号 `\div` 等模板，支持直接点击任意嵌套空槽位（如积分后空位）精准切换输入位置。
- **独立字母分页**：将 26 个英文字母与希腊字母整合至独立字母分页并以柔和分隔线区分，变量与符号录入更连贯高效。
- **LaTeX 双向同步与本地矢量渲染**：支持展开 LaTeX 源码双向编辑与行内/独立块一键切换；自研 `MathAST` + `Canvas` 原生矢量绘制公式，长公式支持横向平滑滚动，任意缩放清晰锐利。

### 📚 分册书柜与多色标签管理
- **分册书架 & 全屏书柜**：支持横向滑动书架与全屏书柜网格切换，可自由拖拽调整分册摆放顺序；每个分册可自定义名称、副标题、封面纹理、独立主题色与本地裁切封面图，**100% 允许自由创建同名分册与同名笔记**。
- **搜索浮窗、排序与全局标签**：书架顶部支持带暗色蒙版的悬浮全文搜索与多维度笔记排序（最近打开 / 最近修改 / 创建时间 / 标题 / 字数）；全局标签库支持色板与 `#RRGGBB` 精确取色、拖拽排序与联合筛选。
- **无损图文导入导出与多格式分享**：支持导入本地 `.md` 与图文 `.zip` 笔记包（同分册撞名时提供「新建隔离 / VCS 对比合并 / 存快照覆盖」三选一）；书架「分享笔记」集成 Markdown（`.md` / `.zip`）、单文件 `HTML` 与直接生成的 A4 `PDF`（均支持系统分享与另存到本地）；**整册 ZIP 导出已升级为根目录平铺 `.md` + 共享 `media/`（自动去重），同时 100% 兼容导入旧版嵌套子文件夹 ZIP**。

### ☁️ WebDAV 轻量级 VCS 双向同步与云端导入
MistNote 基于版本控制（VCS）三方合并原理重构了 WebDAV 同步引擎，兼顾手机多端协作与电脑端直接编辑（如 Typora / VS Code + 坚果云）：

- **分册即独立 VCS 仓库（全新平铺结构 & 兼容旧版）**：以**分册**作为唯一同步配置单元（默认纯本地不上传，未绑定分册下的单篇笔记仍保留临时手动上传）。
  - **新结构（默认）**：新建/空分册及升级后的分册采用与 Obsidian / Typora 一致的平铺布局：`MistNote/<分册目录>/<笔记名>.md` + 共享 `MistNote/<分册目录>/media/<sha256>.<ext>` + 轻量索引 `.mistnote-repo.json`（绝不存储任何账号密码），跨笔记相同哈希图片自动去重复用，同名笔记自动追加 4 位短标识防覆盖。
  - **旧结构 100% 向后兼容**：已有嵌套目录（`MistNote/<分册目录>/<笔记目录>/<笔记名>.md + media/`）无需强制改动即可继续正常同步、导入与合并；分册同步设置内提供一键幂等 **「升级云端为平铺目录」** 入口（建议先升级其他设备的 MistNote 再执行）。
  - **内容真值与等长修改检测**：永远以云端 `.md` 的真实内容与 `ETag` 为准；`HEAD` 缺失 `ETag` 时自动回退 `PROPFIND` 校验，即使面对待办勾选（`- [ ]` ↔ `- [x]`）等字节长度完全一致的修改也能精准同步。
- **主页弹性下拉全局刷新**：在书架顶部继续下滑即可拉出带临界阻尼回弹动效的刷新环，一键完成所有已绑定分册仓库的双向同步，自动拉取云端更新与同分册内新增笔记（云端新分册保持显式管理、不自动创建）。
- **三方自动合并（Diff3）与双模式冲突处理**：
  - 本地维护公共祖先 `BASE` 快照与行级 Myers Diff3 引擎：双端修改不同段落时**后台静默自动合并**，零打扰保留双方改动。
  - 双端修改同一段落发生真冲突时，后台仅标记橙红色 **「存在冲突」** 置顶提醒，绝不打断阅读或编辑；设置页提供 **「高级块级冲突合并」** 开关——**关闭（简易模式）** 弹出简洁三选一（保留本地 / 采用云端 / 均保留并生成 `[冲突]` 独立副本），**开启（高级模式）** 进入逐块对比合并视图（支持每块选本地 / 云端 / 保留双方及快捷全选）。
- **本地 10 次历史快照与自动孤儿图片清理（GC）**：云端拉取覆盖、自动合并与冲突解决前自动留存最近 **10 次**本地快照，可在编辑器或笔记菜单随时预览并一键恢复；平铺模式下每次同步 / 下拉刷新会自动扫描并清理不再被分册内任何笔记引用的云端冗余图片（若存在未解决冲突、云端缺失或尚未拉取的远端 `.md` 则自动熔断保护，绝不误删）。
- **云端强删自愈 & UUID 防重名碰撞**：严格区分 HTTP `404` 与网络超时/限流（`429/503` 绝不误判）；云端文件被删时绝不静默删本地，自动打红色 **「未同步」** 标签置顶顺位第一，点击可选择「重新上传恢复（连同 `media/` 完整补传）」或「确认删除本地」；本地删除笔记则同步 `DELETE` 云端对应目录。所有分册与笔记按 `UUID` 隔离身份，允许任意重名并在云端撞名时自动追加 4 位短标识目录防覆盖。
- **多账号加密与省流策略**：支持坚果云、Nextcloud、Alist 等多个标准 WebDAV 账号（密码经 Android Keystore AES-GCM 加密存储），提供连接测试、仅 Wi-Fi 同步、超大附件跳过阈值（`5 / 10 / 20 / 50 MB`）、SHA-256 增量与附件去重、云端 `MOVE` 零重传迁移，以及外部导入菜单内的「从 WebDAV 下载 / 导入」。

<div align="center">
  <img src="docs/images/webdav_settings.jpg" alt="WebDAV 云同步管理" width="240" /><br />
  <sub><b>WebDAV 多账号管理与省流策略</b></sub>
</div>

### 🎨 Material Design 3 规范与个性化外观
- **Material You 动态取色**：全面适配 Android 12+ 壁纸动态取色，内置「跟随系统 / 明亮纸张 / 深邃暗夜」色彩模式与自定义 **Hex / RGB** 调色盘。
- **全局自定义背景**：支持裁切本地图片设为全局背景，并自由调节背景遮罩不透明度以兼顾观感与文字可读性。

---

## 📸 界面预览

<div align="center">
<table>
  <tr>
    <td align="center" width="25%"><img src="docs/images/math_render.jpg" alt="原生矢量公式渲染" /><br /><sub><b>原生矢量公式渲染</b></sub></td>
    <td align="center" width="25%"><img src="docs/images/editor_insert.jpg" alt="12类内容一键快捷插入" /><br /><sub><b>12 类丰富内容快捷插入</b></sub></td>
    <td align="center" width="25%"><img src="docs/images/tag_management.jpg" alt="全局标签管理与精确取色" /><br /><sub><b>全局标签与 #RRGGBB 取色</b></sub></td>
    <td align="center" width="25%"><img src="docs/images/shelf_home.jpg" alt="纸张浅色主题书架" /><br /><sub><b>纸张浅色主题书架</b></sub></td>
  </tr>
</table>
</div>

---

## 🔒 本地数据存储与隐私

MistNote 默认将全部数据保存在应用私有存储空间内（默认不上传云端、不污染系统公共相册；如需多端备份，可按需配置自有 WebDAV 账号）：

```text
<app_filesDir>/mistnote_workspace/
├── workspace_index.json             # 分册、标签、外观与笔记元数据索引（WebDAV 密码经 Keystore 加密，原子写入防损坏）
├── notebooks/<bookId>/<id>.md       # 每篇笔记独立保存为标准 UTF-8 Markdown 文件（UUID 命名支持任意重名）
├── covers/                          # 分册自定义封面裁切图
├── backgrounds/                     # 全局自定义背景裁切图
├── media/                           # 本地全局哈希去重图片存储（JPEG 92% 与导入附件）
└── .sync_repos/<bookId>/            # 分册 VCS 私有同步元数据（BASE 祖先、冲突缓存、最近 10 次历史快照与删除墓碑）
```

- **直接拍摄的照片**：调用系统相机拍摄的原始照片临时写入应用私有缓存 `cache/camera_raw/`（不进入系统相册），确认插入或取消后自动清除缓存原图并保存至私有 `media/` 目录。
- **便携备份**：导出整本分册 `.zip` 时采用根目录平铺 `<笔记名>.md` + 共享 `media/<sha256>.<ext>`（自动去重并保留 `.mistnote-repo.json` 与封面），同时完整兼容导入旧版套子文件夹的历史 ZIP 包。
- **可选 WebDAV 云端仓库目录（v1.1.3 起默认平铺）**：
  - **新版平铺布局（新建/升级分册默认）**：`MistNote/<分册目录>/<笔记名>.md`、`MistNote/<分册目录>/media/<sha256>.<ext>` 与 `.mistnote-repo.json`（不含任何敏感凭证），跨笔记图片自动去重且每次同步自动清理孤儿图片，更贴合 Obsidian / Typora 桌面端直接读写。
  - **旧版嵌套布局（完全兼容）**：已有 `MistNote/<分册目录>/<笔记目录>/<笔记名>.md + media/<sha256>.<ext>` 分册继续无缝双向同步，也可在「分册同步设置」中一键升级为平铺目录。

---

## 🛠️ 从源码构建

### 环境要求
- Android Studio（支持 Kotlin + Jetpack Compose）
- JDK 11+
- Android SDK（`minSdk 26` / `targetSdk 36`）

### 构建命令
```bash
git clone https://github.com/EternalMistdream/MistNote.git
cd MistNote

# 构建 Debug APK
./gradlew assembleDebug

# 构建 Release APK（已启用 R8 混淆与资源裁剪）
./gradlew assembleRelease
```

---

## 🤖 声明与开源协议

- **AI 协作声明**：本项目在开发与迭代过程中使用了 AI 辅助编程协作，并经过实机测试与持续打磨。
- **开源协议**：本项目基于 [MIT License](LICENSE) 开源。如上所述，项目现已停止积极维护，仓库将保留供参考与学习，欢迎在遵循协议的前提下自行 Fork 并延续开发。

