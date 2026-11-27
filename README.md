# 单词本（WordNote）

一个基于 Android 原生 Kotlin + XML 的背单词 App，内置 **4545 词大学英语四级词库**，支持搜索、单词测试（选择题 / 拼写两种模式）、卡片背词、错题本、词库导入、数据看板、每日目标与连续打卡、单词发音。

- 包名：`com.example.iot_test`
- 最低版本：Android 13（minSdk 33），compileSdk 37
- 语言：Kotlin，UI 用传统 View/XML（布局全部 `findViewById`，未用 ViewBinding）

## 作业要求对应

| 作业项 | 实现 |
|---|---|
| **P2 数据看板** | `DashboardActivity` + 自绘 `BarChartView`：词库总数、错题数、累计答题、正确率、**今日目标进度、连续打卡天数**、近 7 天练习柱状图、今日学习总结与建议 |
| **必做：词库导入** | 通过系统文件选择器（SAF）选 JSON 文件导入，支持 JSON 数组与 `en,音标,中文` 行文本两种格式，按小写去重，导入词与内置词库合并 |
| **必做：错题本模块** | 答错自动入错题本；错题本页可查看、单条移除、清空、**只重做错题**（不足 2 个时拦截并提示） |
| **自选：TTS 单词发音** | 系统 `TextToSpeech`，en-US、语速 0.85，列表、答题页、卡片背词均可朗读 |
| **额外亮点** | 拼写测试模式、卡片背词（认识/不认识 + 已认识词自动跳过测试）、每日目标可调、连续打卡统计 |

## 页面与截图

| 首页（搜索 + 列表 + 六个入口） | 单词测试（选择题模式） |
|---|---|
| ![首页](docs/screenshots/01_home.png) | ![测试](docs/screenshots/02_quiz.png) |

| 拼写测试（看中文写英文） | 卡片背词（点击翻面） |
|---|---|
| ![拼写](docs/screenshots/05_spell.png) | ![卡片](docs/screenshots/06_card.png) |

| 错题本 | 数据看板 |
|---|---|
| ![错题本](docs/screenshots/03_wrongbook.png) | ![看板](docs/screenshots/04_dashboard.png) |

## 功能说明

### 1. 首页 `MainActivity`
- 顶部统计副标题：`四级词库 N 词 · 错题 X 个 · 今日 X/目标 · 连续 N 天`
- 搜索框：可按英文或中文释义实时过滤
- 六个入口：导入词库 / 开始测试 / 错题本 / 数据看板 / 卡片背词 / 每日目标
- 单词列表：英文、音标、中文释义，右侧「发音」按钮

### 2. 单词测试 `QuizActivity`（两种模式）
**选择题模式**
- 每次随机抽 10 题，每题 4 个选项（正确释义 + 3 个干扰项）
- 答对变绿；答错所选变红、正确项变绿，并提示「已自动加入错题本」

**拼写模式**（右上角「拼写模式」按钮切换）
- 给出中文释义，用户在输入框写出英文
- 比较时忽略大小写、空格、连字符（`history` / `History` 都算对）
- 拼错时显示你写的内容 + 正确答案，并自动加入错题本
- 键盘上点「完成」等同于点「提交答案」

顶部实时显示「已答对 N 题」与「第 N / 10 题」。

### 3. 卡片背词 `CardActivity`
- 先只显示英文 + 音标，点击卡片翻面显示中文释义
- 「认识」→ 记入 `known_words.json`，**以后测试抽题不再出现**（并计入已认识统计）
- 「不认识」→ 自动加入错题本
- 每张卡片记一次练习，计入今日目标与 7 天趋势图；单轮 20 张
- 队列只取「还没背过」的词，全部背完会提示去测试或导入新词

### 4. 错题本 `WrongBookActivity`
- 展示所有答错过的单词
- 单条移除、一键清空
- 「重做错题」：只针对错题生成测试；错题不足 2 个时 toast 拦截（干扰项不够）

### 5. 数据看板 `DashboardActivity`
- 词库总数（内置 + 导入）、错题本数量
- 累计答题次数、正确率（带进度条）
- **今日目标**：`今日目标 3 / 30 个` + 进度条 + 还差多少个 / 已达成提示
- **连续打卡**：自动按每日练习记录计算连续天数（今天没练不会立刻清零）
- 近 7 天练习趋势柱状图（`BarChartView` 自绘，无需第三方图表库）
- 今日学习总结与建议文案（含已认识数、目标、连续天数）

### 6. 每日目标 `MainActivity.showGoalDialog`
- 首页「每日目标」按钮可选择 10 / 20 / 30 / 50 个每天，存入 `SharedPreferences`
- 首页副标题、看板进度、测试结束弹窗都读取同一个目标值

### 7. 词库与持久化
- 内置词库：`app/src/main/assets/words.json`，4545 词（大学英语四级，含音标与中文释义）
- 导入的词：`filesDir/imported_words.json`
- 错题本：`filesDir/wrong_book.json`
- 已认识：`filesDir/known_words.json`
- 学习统计与目标：`SharedPreferences`（`word_app`）
- `WordStore` 内置 `cachedAll` 内存缓存，避免每次都重新解析 4545 词 JSON

## 项目结构

```
app/src/main/
├── assets/words.json                    # 内置四级词库（4545 词）
├── java/com/example/iot_test/
│   ├── MainActivity.kt                  # 首页：列表 / 搜索 / 导入 / 入口 / 目标设置
│   ├── QuizActivity.kt                  # 单词测试：选择题 + 拼写两种模式
│   ├── CardActivity.kt                  # 卡片背词（认识 / 不认识）
│   ├── WrongBookActivity.kt             # 错题本
│   ├── DashboardActivity.kt             # 数据看板（含目标与打卡）
│   ├── Word.kt                          # 数据模型 en / phonetic / cn
│   ├── WordStore.kt                     # 词库、错题、已认识、统计、目标的统一读写
│   ├── WordAdapter.kt                   # 首页列表适配器
│   ├── WrongAdapter.kt                  # 错题本适配器
│   ├── TtsHelper.kt                     # 系统 TTS 封装
│   └── BarChartView.kt                  # 自绘柱状图
└── res/
    ├── layout/                          # 7 个布局文件
    ├── drawable/                        # 卡片 / 输入框 / 按钮 / 选项等背景
    └── values/                          # strings / colors / themes
```

## 运行步骤

1. Android Studio 打开工程根目录，等待 Gradle Sync 完成
2. 启动一个 API 33 及以上的模拟器（或连真机）
3. 点 Run ▶️ 安装运行；也可以在命令行构建：

```bash
# Windows：必须用 Android Studio 自带的 JDK
set JAVA_HOME=D:\android studio\jbr
gradlew.bat assembleDebug
```

APK 输出：`app/build/outputs/apk/debug/app-debug.apk`

## 导入词库格式

支持两种，任选其一保存为 `.json` 或 `.txt` 后在选择器里选中：

```json
[
  { "en": "abandon", "phonetic": "/əˈbændən/", "cn": "v 放弃，抛弃" },
  { "en": "ability", "phonetic": "/əˈbɪləti/", "cn": "n 能力，才能" }
]
```

或按行：

```
abandon,/əˈbændən/,v 放弃，抛弃
ability,/əˈbɪləti/,n 能力，才能
```

导入时按英文小写去重，重复词不会重复计入。

## 说明 / 已知限制

- 单词释义前的词性沿用词库原始缩写（`n` / `v` / `adj` / `adv` 等），未做中文汉化
- 「累计答题 / 正确率」只统计测验答题；「今日目标 / 7 天趋势」把卡片背词也计入，所以柱状图叫「练习次数」
- 模拟器没有音频输出设备，点发音时系统 Audio HAL 可能打印 `SIGABRT` 日志，属于模拟器问题，App 不会崩溃；真机播放正常
- 界面文字全部为中文且写死在代码/布局里，不跟随系统语言变化
- 文件选择器（系统组件）的显示语言跟随系统语言，其中 `Download` 是文件夹名本身，不会翻译
