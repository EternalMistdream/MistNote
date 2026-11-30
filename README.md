# MistNote

**MistNote** 是一款专为 Android 平台打造的所见即所得（WYSIWYG）Markdown 笔记与公式推导应用，基于 Jetpack Compose 与 Material Design 3 构建，围绕移动端触控阅读、沉浸式块级编辑、原生矢量数学公式排版与高帧率物理动效进行了深度优化。

---

## 核心特性

### 1. 严格分离的阅读与编辑体验
- **默认纯阅读模式**：进入笔记默认处于只读视图，隐藏输入法、光标与工具栏，仅保留左上角悬浮返回按钮；阅读模式下支持直接点击勾选待办清单（`Checkbox`）并即时落盘保存。
- **双击 / 长按进入编辑**：双击或长按正文区域即可切换至编辑模式，系统返回键在编辑存在未保存改动时会弹窗提示保存或放弃，避免误触退出丢失内容。
- **实时行内与块级 Markdown 渲染**：
  - 支持多级标题（`H1`–`H6`）、无序/有序列表、可交互待办清单、引用块、分割线、`[TOC]` 文档大纲、脚注、可视化表格与多语言语法高亮代码块。
  - 支持粗体、斜体、下划线、删除线、高亮标记、上下标、行内代码、超链接及单元格内联 Markdown 渲染。
  - 支持 5 类 Alert 提示卡片（`NOTE` / `TIP` / `IMPORTANT` / `WARNING` / `CAUTION`），一键切换类型或转为源码模式双向编辑。

### 2. Desmos 风格矢量数学公式引擎
- **原生矢量排版**：自研 `LatexCodec` + `MathAst` + `MathCanvas`，使用 Compose `Canvas` 原生绘制分式、根号、上/下标、定积分/二重/环路积分、求和/连乘、极限、矩阵、分段函数（`\begin{cases}`）与条件长箭头（`\xrightarrow`）等结构，无需依赖 WebView。
- **槽位式可视化公式键盘**：内置常用、符号·箭头、微积分、矩阵、函数·希腊字母与公式模板库，支持空槽位跳转、光标定位以及与 LaTeX 源码的双向实时同步；唤起公式抽屉时自动清焦并降下软键盘与输入法悬浮窗。

### 3. 悬浮控件岛与 120Hz 物理动效
- **上下悬浮控件岛**：编辑区顶部与键盘上方均采用胶囊形态的悬浮控件岛设计，正文可从顶部控件岛与渐隐蒙版下方顺滑滚动穿过；底部控件岛提供数学公式、标题层级、列表、待办、引用、行内格式条及 `+` 四列扩展插入抽屉。
- **高刷与 LTPO 守护**：通过 `HighRefreshRateController` 与 `LtpoFrameRateGuard` 在手势滑动、弹簧动画、编辑输入及状态落盘期间保持高刷新率输出，静止后交还系统省电。

### 4. 分册书架、全局标签与个性化外观
- **横滑书架与全屏书柜**：支持书脊纹理、独立主题色与本地裁切封面图（主题色与封面图完全解耦），支持切换横滑书架与三列网格书柜视图。
- **全局标签库**：支持新建/编辑/删除全局标签、笔记内长按拖拽排序以及按分册与标签联合筛选。
- **通用图像裁切与全局背景**：内置支持自由比例与锁定比例（3:4、9:20、16:9 等）、90° 旋转和 EXIF 自动纠偏的图片裁切器，可用于分册封面、全局背景壁纸及正文插图。
- **Material You 动态取色（MD 取色）**：支持 Android 12+ 壁纸动态取色，并提供跟随系统、明亮纸张、深邃暗夜、暖色护眼四种模式。
- **多格式导入导出**：支持本地 `.md` 原文件导入与持久化存储、`.md` / `.html` 导出、系统分享以及 PDF 打印导出。

---

## 技术栈与环境要求

| 项目 | 规格 |
| :--- | :--- |
| 语言 | Kotlin `2.2.10` |
| UI 框架 | Jetpack Compose (`compose-bom:2026.02.01`) + Material 3 |
| Android Gradle Plugin | `9.3.3` |
| Gradle | `9.5.0` |
| SDK 版本 | `minSdk 26` / `targetSdk 36` / `compileSdk 37` |
| 持久化 | 本地 UTF-8 `.md` 文件 + `workspace_index.json` + `StateFlow` 单一数据源 |

---

## 目录结构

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

---

## 构建与环境变量配置

### 1. Android SDK 与 JDK 配置
请确保本地已安装 Android SDK 与 JDK（Gradle Daemon 工具链配置为 JVM 25，亦可使用 Android Studio 自带的 JBR）：

- 方式 A：在系统环境变量中配置 `ANDROID_HOME`（指向本地 Android SDK 目录）和 `JAVA_HOME`。
- 方式 B：在项目根目录的 `local.properties`（已被 `.gitignore` 忽略，切勿提交到版本库）中指定 `sdk.dir`。

### 2. Release 签名配置（可选）
项目已移除所有硬编码签名路径，构建 Release 包时可通过**环境变量**或 `local.properties` 传入签名信息：

| 环境变量名 | `local.properties` 键名 | 说明 |
| :--- | :--- | :--- |
| `MISTNOTE_STORE_FILE` | `RELEASE_STORE_FILE` | Keystore 签名文件路径 |
| `MISTNOTE_STORE_PASSWORD` | `RELEASE_STORE_PASSWORD` | Keystore 密码 |
| `MISTNOTE_KEY_ALIAS` | `RELEASE_KEY_ALIAS` | 密钥别名（默认 `mistnote`） |
| `MISTNOTE_KEY_PASSWORD` | `RELEASE_KEY_PASSWORD` | 密钥密码 |

未配置上述变量时，仅会跳过 Release 自动签名，Debug 构建与单元测试不受影响。

### 3. 运行测试与构建

```powershell
# 运行本地单元测试（MistNoteCoreTest）
.\gradlew.bat testDebugUnitTest

# 构建 Debug APK
.\gradlew.bat assembleDebug

# 构建 Release APK（需配置签名环境变量或 local.properties）
.\gradlew.bat assembleRelease
```
