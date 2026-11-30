package com.mistdream.mistnote.data

object SampleData {
    val welcomeMarkdown = """
[TOC]

## 所见即所得，为手机而生的 Typora 体验

欢迎来到 **MistNote**！这是一款严格遵循 **Material Design 3** 规范的实时预览 Markdown 笔记软件。你正在看到的每一个段落、表格与数学公式，都可以**直接点击并实时编辑**。

> [!TIP]
> 点击底部键盘上方的**悬浮控件岛**，即可一键插入各级标题、待办事项、表格、提示块以及 **Desmos 风格槽位数学公式**，无需手敲繁琐语法！

### 核心文本样式一览

MistNote 完整对齐 Typora 行内语法：支持 **加粗强调**、*斜体文字*、~~删除线~~、==重点高亮标记==、`inlineCode()` 行内代码，以及行内数学公式如质能方程 ${'$'}E = m c^{2}${'$'} 与欧拉恒等式 ${'$'}e^{i \pi} + 1 = 0${'$'}。

### 交互式任务列表

- [x] 支持自定义封面、图案与配色的**笔记分册书架**
- [x] 丝滑跟手的键盘上方**悬浮控件岛**与 `+` 扩展面板
- [x] 像 **Desmos** 一样点击槽位填空的数学公式键盘
- [ ] 点击左侧复选框试试完成这一项待办吧！

### 可视化实时表格

| 功能模块 | 桌面端 Typora | MistNote 移动端优化 |
| :--- | :---: | :--- |
| 实时渲染 | 光标进出无缝切换 | 段落实时着色 + 失焦纯净渲染 |
| 数学公式 | 纯手打 LaTeX 源码 | **Desmos 槽位模板填空** + 双向源码 |
| 笔记管理 | 本地文件夹树 | **可自定义封面的分册书架** + `.md` 落盘 |

### 独立数学公式块（点击公式可直接可视化修改）

$$
\int_{a}^{b} f(x) dx = F(b) - F(a)
$$
    """.trimIndent()

    val calculusMarkdown = """
[TOC]

## 微积分与线性代数常用公式速查

> [!IMPORTANT]
> 下方所有数学公式均由 MistNote 矢量公式引擎原生渲染。**直接轻触任意公式**，即可唤起 **Desmos 风格填空面板**修改上下限、分子分母或矩阵元素！

### 1. 牛顿-莱布尼茨公式与广义积分

设函数 ${'$'}f(x)${'$'} 在区间 ${'$'}[a, b]${'$'} 上连续，则定积分满足：

$$
\int_{a}^{b} \frac{x^{2} + 1}{\sqrt{x}} dx
$$

著名的高斯积分（概率论正态分布基础）：

$$
\int_{-\infty}^{\infty} e^{-x^{2}} dx = \sqrt{\pi}
$$

### 2. 重要极限与泰勒级数展开

自然常数 ${'$'}e${'$'} 的极限定义与麦克劳林级数：

$$
\lim_{n \to \infty} (1 + \frac{1}{n})^{n} = \sum_{k=0}^{\infty} \frac{1}{k!}
$$

### 3. 矩阵、行列式与分段函数

二阶旋转变换矩阵：

$$
\begin{pmatrix} \cos(\theta) & -\sin(\theta) \\ \sin(\theta) & \cos(\theta) \end{pmatrix}
$$

绝对值与激活函数分段表示：

$$
\begin{cases} x^{2} & x \ge 0 \\ -x & x < 0 \end{cases}
$$
    """.trimIndent()

    val csAlgorithmMarkdown = """
## 快速排序与分治递归分析

> [!NOTE]
> 代码块支持语法高亮、行号显示、语言切换与一键复制。

### 递推时间复杂度

在平均情况下，分治递归满足主定理递推式：

$$
T(n) = 2 T(\frac{n}{2}) + n
$$

其期望时间复杂度为 ${'$'}O(n \ln(n))${'$'}。

### Kotlin 原地分区实现

```kotlin
fun quickSort(arr: IntArray, low: Int, high: Int) {
    if (low >= high) return
    val pivot = arr[(low + high) ushr 1]
    var i = low
    var j = high
    while (i <= j) {
        while (arr[i] < pivot) i++
        while (arr[j] > pivot) j--
        if (i <= j) {
            val tmp = arr[i]
            arr[i] = arr[j]
            arr[j] = tmp
            i++
            j--
        }
    }
    quickSort(arr, low, j)
    quickSort(arr, i, high)
}
```

### 常见排序算法对比

| 算法 | 平均复杂度 | 最坏复杂度 | 稳定性 |
| :--- | :---: | :---: | :---: |
| 快速排序 | `O(n log n)` | `O(n^2)` | 不稳定 |
| 归并排序 | `O(n log n)` | `O(n log n)` | 稳定 |
| 堆排序 | `O(n log n)` | `O(n log n)` | 不稳定 |
    """.trimIndent()

    val journalMarkdown = """
## 阅读摘录与近期计划

> 纸上得来终觉浅，绝知此事要躬行。

### 本周阅读与创作清单

1. 整理《数学分析》定积分换元法课堂笔记
2. 为项目编写清晰的架构设计 `.md` 文档并导出 PDF
3. 测试相册插图与自定义分册封面功能

---

脚注示例：MistNote 底层直接将每篇笔记保存为标准 UTF-8 编码的 Markdown 文件[^1]，随时可导出到桌面端 Typora 无缝继续编辑。

[^1]: 支持 `.md` 原文件导入导出、独立排版 HTML 导出以及系统级 PDF 打印。
    """.trimIndent()
}
