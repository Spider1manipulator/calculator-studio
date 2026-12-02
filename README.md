# 弦算 · Calculator Studio

弦算是一款用 JavaFX 编写的中文桌面科学计算器。键入算式就能看到结果，选中一段表达式再点函数键，就能给这段补上函数和括号。按下等号后，算式会存入历史，读数旁的像素火箭随之升空。

[下载 Windows x64 便携版](https://github.com/Spider1manipulator/calculator-studio/releases/download/v1.5.1/CalculatorStudio-1.5.1-Windows-x64.zip) · [查看发行说明](https://github.com/Spider1manipulator/calculator-studio/releases/tag/v1.5.1)

![深色工作台，输入 log2(32) + ln(e) 得到 6，左侧为科学函数，右侧为数字键盘](docs/images/calculator.png)

## 下载后算第一题

1. 在 Windows 10 或 11 的 64 位电脑上下载便携版，完整解压 ZIP。打开其中的 `CalculatorStudio` 文件夹，双击 **CalculatorStudio.exe**。包内附有 Java 和 JavaFX 运行时，可离线使用。
2. 输入 `log2(32) + ln(e)`。实时预览会显示 **6**，因为两项分别等于 5 和 1。按 **Enter** 或 **=** 保存本次计算。
3. 按 **Ctrl+H** 打开历史记录。点击刚才的条目，即可回填算式并继续编辑。使用三角函数时，在显示区右上角选择 **DEG**（角度）或 **RAD**（弧度）。

移动便携版时，请一起移动整个解压文件夹。

<details>
<summary>查看浅色主题中的历史回填界面</summary>

![浅色主题的历史抽屉，条目同时显示原算式、计算结果 6 和 DEG 单位](docs/images/history.png)

</details>

## 像素动效

打开应用时，竖向二进制字符流落入底部进度条。按任意键或点击可跳过。计算成功时，星球自转半圈，小行星沿环带前进四分之一圈，红头火箭升空后逐渐淡出。

![计算成功后星球转动，火箭拖着逐渐消散的像素尾焰飞远](docs/images/rocket.gif)

<details>
<summary>播放启动界面的二进制代码雨</summary>

![启动动画，紫蓝色字符流从不同高度落入底部进度条](docs/images/startup.gif)

</details>

## 常用算式与函数

| 输入 | 条件 | 结果 |
|---|---|---|
| `log2(32) + ln(e)` | 任意 | 6 |
| `logBase(3, 81)` | 参数顺序为底数、真数 | 4 |
| `sin(30) + cos(60)` | DEG（角度） | 1 |
| `asin(0.5)` | DEG | 30 |
| `sin(pi / 2)` | RAD（弧度） | 1 |
| `2^-3` | 任意 | 0.125 |
| `2^3^2` | 幂运算从右向左结合 | 512 |
| `5! / (3! * 2!)` | 任意 | 10 |

科学面板按“常用”“三角”“对数”分组。点击函数会插入带括号的模板，选中已有表达式再点函数，可以直接将所选部分当作参数。历史记录可回填原算式并恢复角度单位。可在顶部切换深浅主题或开启按键音。

| 类别 | 可直接输入的写法 |
|---|---|
| 幂、根、指数 | `x^y`、`pow(x,y)`、`sqrt(x)`、`cbrt(x)`、`exp(x)` |
| 对数 | `ln(x)`、`log(x)` / `log10(x)`、`log2(x)`、`logBase(b,x)` |
| 三角与反三角 | `sin`、`cos`、`tan`、`asin`、`acos`、`atan` |
| 其他 | `abs(x)`、`floor(x)`、`ceil(x)`、`fact(n)` / `n!`、`%`、常数 `pi` / `π`、`e` |

基础十进制计算可直接求出 `0.1 + 0.2 = 0.3`。循环小数除法保留 34 位有效数字，三角和对数函数使用数值近似。阶乘接受 0 至 170 的整数。百分号始终表示除以 100，例如 `200 × (1 + 10%) = 220`。负号和幂遵循数学优先级，例如 `-2^2 = -4`，`(-2)^2 = 4`。

## 键盘操作

| 操作 | 按键 |
|---|---|
| 计算并记入历史 | Enter 或 = |
| 清空当前算式、关闭打开的历史抽屉 | Esc |
| 删除选区或前一个字符 | Backspace |
| 切换正负号 | F9 |
| 打开或关闭历史记录 | Ctrl+H |
| 复制结果 | Ctrl+Shift+C |
| 编辑、选择、粘贴表达式 | 方向键、Ctrl+A、Ctrl+C、Ctrl+V |

设置和最近 50 条历史保存在 `%LOCALAPPDATA%/CalculatorStudio/notebook.json`。计算和历史读写均在本机进行。默认使用深色主题、DEG 和静音。

## 从源码构建

需要完整的 64 位 JDK 25。首次构建需要联网下载 Maven 和依赖。项目附带 Apache Maven Wrapper，常规 Windows 构建使用项目目录内的缓存。

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File ".\scripts\compile.ps1"
powershell -NoProfile -ExecutionPolicy Bypass -File ".\scripts\run.ps1"
```

也可在项目根目录使用 `mvnw.cmd test` 或 `mvnw.cmd javafx:run`。macOS 和 Linux 用户可使用 `sh ./mvnw test` 和 `sh ./mvnw javafx:run`；本次桌面发行版及交互验证面向 Windows x64。

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File ".\scripts\package.ps1" -IncludeCoursework
```

打包脚本运行测试，从 Gluon 下载与项目版本一致的 Windows x64 JavaFX JMOD，使用 jlink 和 jpackage 生成带运行时的应用。可通过 `-JdkPath` 指定用于打包的完整 JDK，通过 `-Destination` 指定新的空输出目录。默认输出在 `dist` 下，按构建时间建目录。

| 产物 | 用途 |
|---|---|
| `CalculatorStudio` 文件夹 | 本机启动、演示 |
| `*-Windows-x64.zip` | 给 Windows 用户下载 |
| `*-source.zip` | 源码、测试、Wrapper 和打包脚本，可用于 GitHub |
| `*-coursework.zip` | 采用 `-IncludeCoursework` 时生成，附源码包、Windows 包、项目说明及本地已有的设计与对话记录 |

计算规则位于 `studio.calc.math`，编辑交互位于 `studio.calc.ui`，本地存储位于 `studio.calc.store`。JavaFX CSS 位于 `src/main/resources/studio/calc/workbench.css`。单元测试位于 `src/test/java`。应用源码采用 MIT 许可。随附运行时和依赖的许可见第三方组件清单。[MIT 许可](LICENSE) · [第三方组件](third-party/README.md)
