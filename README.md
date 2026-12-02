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

## ✨ 核心特性

### 🪶 极致轻量化与纯原生性能
- **超小体积**：开启 R8 混淆与资源极限裁剪，Release APK 安装包仅约 **1.8 MB**，空白安装储存占用约 **5.5 MB**。
- **纯原生驱动**：完全基于 **Kotlin + Jetpack Compose** 构建，无 WebView 与臃肿跨端运行时开销；内置高刷新率适配与物理阻尼抽屉，滚动与编辑跟手顺滑。
- **零后台零流量**：纯离线本地运行，实测网络流量消耗 **0 B**，无广告、无账号强制绑定。

### 📝 无限接近 Typora 的实时预览体验
- **阅读编辑分离**：默认以纯净阅读视图打开笔记，隐藏工具栏与输入法防止误触；阅读态支持直接勾选待办清单并自动保存，提供快捷目录大纲入口。
- **双击 / 长按秒切编辑**：随时切入实时编辑态；退出编辑返回阅读视图时，页面会自动平滑滚动，使最后编辑光标行居中定位。
- **上下悬浮控件岛**：顶部与键盘上方均采用悬浮控件岛设计，涵盖撤销/重做、标题层级、列表、待办、引用、行内格式与 **12 类快捷插入面板**（相册、拍摄、公式块、行内公式、表格、代码块、列表、引用、TIP 提示块、分割线、链接等）。
- **完整 Markdown 语法**：支持多级标题、`[TOC]` 目录、交互式任务列表、Tip 提示块、代码块（含语法高亮与行号）、自适应表格（支持单元格内联格式）、脚注与图片裁切插入。

### ∑ 可视化结构化数学公式编辑
- **Desmos 风格填空面板**：点击任意行内公式或独立公式块即可唤起可视化公式编辑器，内置分式、根号、上下标、微积分、极限、求和连乘、矩阵、分段函数与条件箭头等模板，自动管理空槽位与光标跳转。
- **LaTeX 双向同步**：支持随时展开 LaTeX 源码栏双向编辑与复制，一键切换行内公式与独立公式块。
- **本地原生矢量渲染**：自研 `MathAST` + `Canvas` 矢量引擎直接在本地绘制公式，不依赖 WebView/KaTeX 网页加载，长公式支持横向平滑滚动，任意缩放清晰锐利。

### 📚 分册书柜与多色标签管理
- **分册书架 & 全屏书柜**：支持横向滑动书架与全屏书柜网格切换，可自由拖拽调整分册摆放顺序；每个分册可自定义名称、副标题、封面纹理、独立主题色与本地裁切封面图。
- **全局标签与联合筛选**：支持按分册与全局标签联合筛选、全文检索与置顶排序；长按笔记即可快捷增删与排序标签，支持色板与 `#RRGGBB` 十六进制精确取色。
- **无损图文导入导出**：支持导入本地 `.md` 与包含本地图片的 `.zip` 笔记包，支持导出为 `.md`、图文 `.zip` 包、`HTML` 或直接打印为 PDF。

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

MistNote 将全部数据保存在应用私有存储空间内（不上传云端，不污染系统公共相册）：

```text
<app_filesDir>/mistnote_workspace/
├── workspace_index.json         # 分册、标签、外观与笔记元数据索引（原子写入防损坏）
├── notebooks/<bookId>/<id>.md   # 每篇笔记独立保存为标准 UTF-8 Markdown 文件
├── covers/                      # 分册自定义封面裁切图
├── backgrounds/                 # 全局自定义背景裁切图
└── media/                       # 正文插入图片（JPEG 92%）与 ZIP 导入附件
```

- **直接拍摄的照片**：调用系统相机拍摄的原始照片临时写入应用私有缓存 `cache/camera_raw/`（不进入系统相册），确认插入后自动校正 EXIF 并压缩保存至私有 `media/` 目录。
- **便携备份**：导出 `.zip` 包时自动打包 `media/` 内关联图片并转换为相对路径，重新导入即可完整还原图文排版。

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
- **开源协议**：本项目基于 [MIT License](LICENSE) 开源，欢迎提交 Issue、建议或 Pull Request！

