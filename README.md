<div align="center">

# ✨ MistNote

**为移动端触控体验而生的所见即所得 Markdown 与矢量数学公式笔记应用**

[![Version](https://img.shields.io/badge/Version-v1.0.1-335CA8?style=for-the-badge)](https://github.com/)
[![Platform](https://img.shields.io/badge/Android-8.0%2B%20(API%2026--37)-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://developer.android.com/)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.2.10-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white)](https://developer.android.com/jetpack/compose)

[核心特性](#-核心特性) · [v1.0.1 更新亮点](#-v101-更新日志) · [技术栈](#-技术栈与环境要求) · [目录结构](#-目录结构) · [构建指南](#-构建与环境变量配置)

</div>

---

> [!NOTE]
> **MistNote** 基于 **Jetpack Compose** 与 **Material Design 3** 构建，底层直接以标准 UTF-8 `.md` 文件持久化每一篇笔记，兼顾桌面端 Typora 级别的实时渲染体验与移动端单手触控效率。

## 🌟 核心特性

### 📖 严格分离的阅读与编辑状态机
- **默认纯阅读视图**：打开笔记默认进入无干扰阅读模式，隐藏输入法、光标与工具栏，仅保留左上角悬浮返回按钮；阅读模式下支持**直接勾选待办清单**并即时落盘保存。
- **双击 / 长按进入编辑**：在正文任意区域双击或长按切换为编辑模式；返回阅读模式时，**自动平滑滚动文章使编辑光标所在行居于屏幕正中央**，保持阅读上下文不断裂。
- **实时块级与行内 Markdown 渲染**：
  - 完整支持 `H1`–`H6` 标题、无序/有序列表、交互式待办清单、引用块、分割线、`[TOC]` 目录大纲、脚注、自适应网格线表格（支持单元格内联 Markdown 渲染）以及多语言语法高亮代码块。
  - 支持粗体、斜体、下划线、删除线、高亮标记、上下标、行内代码、超链接与 5 类 GitHub Alert 提示卡片（`NOTE` / `TIP` / `IMPORTANT` / `WARNING` / `CAUTION`）。

### ∑ Desmos 风格原生矢量公式引擎
- **零 WebView 依赖**：自研 `LatexCodec` + `MathAst` + `MathCanvas`，通过 Compose `Canvas` 原生绘制分式、根号、上/下标、定积分/重积分/环路积分、求和/连乘、极限、矩阵、分段函数（`\begin{cases}`）与条件长箭头（`\xrightarrow`）。
- **槽位填空键盘**：内置常用、符号·箭头、微积分、矩阵、函数·希腊字母与模板库，支持空槽位跳转与双向 LaTeX 源码同步；打开公式抽屉时自动清焦并收起输入法及悬浮窗。

### 🏝️ 上下悬浮控件岛与 120Hz 物理动效
- **悬浮控件岛交互**：编辑区顶部与软键盘上方均采用 MD3 胶囊形态悬浮控件岛，搭配随滚动渐显的羽化蒙版，让正文在顶栏与蒙版下顺滑穿行。
- **高刷与 LTPO 守护**：`HighRefreshRateController` 与 `LtpoFrameRateGuard` 在滑动、物理弹簧动画、输入及持久化期间维持满帧输出，静止后交还系统省电。

### 📚 分册书架、全局标签与 Material You 动态取色
- **横滑书架与全屏书柜**：支持书脊纹理、独立主题色与本地裁切封面图（主题色与封面图完全解耦），支持切换横滑书架与三列书柜网格视图。
- **快捷标签与十六进制取色**：在书架长按笔记卡片或编辑内均可增删标签与调整顺序；输入新标签名称后自动建档存入全局标签库，输入框下方提供自适应字数长度的最近使用胶囊，并支持色板与 `#RRGGBB` / `#AARRGGBB` 十六进制取色。
- **Material You（MD 取色）**：支持 Android 12+ 壁纸动态取色，覆盖全局卡片、悬浮控件岛、菜单与系统状态栏，并提供跟随系统、明亮纸张、深邃暗夜、暖色护眼四种主题模式。

---

## 🚀 v1.0.1 更新日志

> [!TIP]
> 本版本重点打磨了阅读/编辑衔接、分册长按快捷打标及自定义十六进制配色体验。

- **光标锚点居中**：从编辑模式返回阅读模式时，自动等待输入法收起并平滑滚动文章，将最后编辑光标所在行定位至屏幕正中央。
- **分册长按管理笔记标签**：在书架页长按任意笔记卡片即可快速增删标签与调整顺序；顶部输入框支持自定义新标签名并自动留档至全局标签库，下方展示自适应宽度的最近使用胶囊标签与自定义色板。
- **十六进制取色支持**：标签颜色选择器新增实时预览与 `#RGB` / `#RRGGBB` / `#AARRGGBB` 十六进制取色输入。
- **表格与交互修复**：修复表格边框等高对齐、列宽适应及单元格内联 Markdown 渲染，支持阅读模式直接勾选待办，并优化文档导入图标与顶部羽化蒙版。

---

## 🛠️ 技术栈与环境要求

| 模块 / 工具 | 版本 / 规格 |
| :--- | :--- |
| **编程语言** | Kotlin `2.2.10` |
| **UI 框架** | Jetpack Compose（`compose-bom: 2026.02.01`）+ Material 3 |
| **构建工具** | Android Gradle Plugin `9.3.3` · Gradle `9.5.0` |
| **Android SDK** | `minSdk 26` · `targetSdk 36` · `compileSdk 37` |
| **持久化方案** | 本地 UTF-8 `.md` 文档 + `workspace_index.json` + `StateFlow` |

---

## 📂 目录结构

<details>
<summary>点击展开完整源码模块说明</summary>

```text
app/src/main/java/com/mistdream/mistnote/
├── MainActivity.kt                     # 应用入口、高刷锁定、路由切换与全局背景/裁切层
├── data/                               # 数据模型、JSON/Markdown 仓库与 StateFlow 状态容器
├── markdown/                           # Markdown 块级/行内解析器、回车控制器与代码高亮
├── math/                               # LaTeX 编解码器、公式 AST、Canvas 矢量渲染与 Desmos 键盘
└── ui/
    ├── components/                     # 物理阻尼底部抽屉、顶部悬浮提示、通用图片裁切器
    ├── editor/                         # Typora 风格阅读/编辑器、悬浮控件岛与标签排序栏
    ├── home/                           # 分册书架、书籍封面卡片与笔记列表
    ├── icons/                          # 自定义矢量图标集
    ├── perf/                           # 高刷新率与 LTPO 帧率守护控制器
    ├── settings/                       # 设置中心与全局标签管理页
    └── theme/                          # MD3 主题色板、动态取色与物理弹簧动效规范
```

</details>

---

## ⚙️ 构建与环境变量配置

### 1. Android SDK 与 JDK 环境
请确保本地已配置 Android SDK 与 JDK（Gradle Daemon 工具链配置为 JVM 25，亦可直接使用 Android Studio 自带 JBR）：
- **环境变量方式**：配置 `ANDROID_HOME`（指向本地 Android SDK 目录）与 `JAVA_HOME`。
- **本地配置文件方式**：在项目根目录 `local.properties`（已被 `.gitignore` 忽略，请勿提交）中指定 `sdk.dir`。

> [!IMPORTANT]
> 本仓库已移除所有硬编码绝对路径与签名密钥，构建 Release 包请通过环境变量或本地 `local.properties` 注入签名参数。

### 2. Release 签名配置（可选）

<details>
<summary>查看环境变量与 local.properties 键名对照表</summary>

| 环境变量名 | `local.properties` 键名 | 说明 |
| :--- | :--- | :--- |
| `MISTNOTE_STORE_FILE` | `RELEASE_STORE_FILE` | Keystore 签名文件路径 |
| `MISTNOTE_STORE_PASSWORD` | `RELEASE_STORE_PASSWORD` | Keystore 密码 |
| `MISTNOTE_KEY_ALIAS` | `RELEASE_KEY_ALIAS` | 密钥别名（默认 `mistnote`） |
| `MISTNOTE_KEY_PASSWORD` | `RELEASE_KEY_PASSWORD` | 密钥密码 |

未配置上述变量时，仅会跳过 Release 自动签名，Debug 构建与单元测试均可正常执行。

</details>

### 3. 常用命令

```powershell
# 运行本地单元测试（MistNoteCoreTest）
.\gradlew.bat testDebugUnitTest

# 构建 Debug APK
.\gradlew.bat assembleDebug

# 构建 Release APK（需提前配置签名环境变量）
.\gradlew.bat assembleRelease
```
