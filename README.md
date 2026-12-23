# 单词本（WordNote）

一个基于 Android 原生 Kotlin + XML 的背单词 App，内置 **4545 词大学英语四级词库**，支持搜索与筛选、**A–Z 字母索引**、单词测试（选择题 / 拼写两种模式，可看提示）、卡片背词、生词收藏与**独立生词本页面**、错题本（可导出）、词库导入、数据看板、**艾宾浩斯遗忘曲线复习**、每日目标与连续打卡、单词发音、**深色模式**。

**本仓库包含两个可独立安装的 App：**

| 模块 | 说明 | 包名 |
|---|---|---|
| **`app`（主 App，2 学分）** | 背单词完整功能 | `com.example.iot_test` |
| **`companion`（伴生模块，1 学分）** | P2 数据看板，独立 APK，跨进程读取主 App 数据 | `com.example.iot_test.companion` |

- 最低版本：Android 13（minSdk 33），compileSdk 37
- 语言：Kotlin，UI 用传统 View/XML（布局全部 `findViewById`，未用 ViewBinding）
- 当前版本：**v1.3.0**（`versionCode 4`），变更见 [CHANGELOG.md](CHANGELOG.md)
- **免安装体验**：[下载 v1.3.0 APK](https://github.com/liujiangnan1228/iot-test/releases/tag/v1.3.0)（主 App + 伴生模块各一个，debug 签名，可直接安装）
- 关键依赖：`androidx.work:work-runtime-ktx`（每日提醒）、`androidx.lifecycle:lifecycle-runtime-ktx` / `lifecycle-viewmodel-ktx` / `lifecycle-livedata-ktx`（协程 + ViewModel）、`androidx.activity:activity-ktx`（`by viewModels()`）、Material 3
- 联网说明：**主 App 运行期不做任何网络请求**；联网只发生在伴生模块的「每日精讲 · 在线例句」卡片（读取主 App 错题本 → HTTPS 访问 dictionaryapi.dev 取英文释义与例句，按词缓存、断网回退）

## 作业要求对应

| 作业项 | 实现 |
|---|---|
| **P2 数据看板（伴生模块）** | 独立 APK `:companion`，通过主 App 的 `WordDataProvider`（ContentProvider）读取词库/错题/收藏/统计，自绘 `TrendChartView` 展示近 7 天趋势，支持 **CSV 导出 + FileProvider 分享**；主 App 看板底部有「打开伴生看板」入口，两端互相关联又可各自独立运行 |
| **强制技术点：艾宾浩斯遗忘曲线** | `ReviewStore` 以 1/2/4/7/15/30 天为间隔给每个学过的词排下次复习时间；答错的词立刻打回第 0 阶段；首页按钮实时显示待复习数量，看板展示记忆强度分布，到期词由 WorkManager 定时推送通知，一点就进复习测试 |
| **必做：词库导入** | 通过系统文件选择器（SAF）选 JSON 文件导入，支持 JSON 数组与 `en,音标,中文` 行文本两种格式，按小写去重，导入词与内置词库合并 |
| **必做：错题本模块** | 答错自动入错题本；错题本页可查看、单条移除、清空、**只重做错题**（不足 2 个时拦截并提示） |
| **自选：TTS 单词发音** | 系统 `TextToSpeech`，en-US、语速 0.85，列表、答题页、卡片背词均可朗读 |
| **额外亮点** | **每日提醒（WorkManager 周期任务 + 通知渠道 + 运行时权限申请与降级）**、A–Z 字母索引快速定位、生词本独立页（只测生词 / 一键清空）、深色模式（一键切换并持久化）、拼写测试模式与拼写提示、卡片背词（认识/不认识 + 已认识词自动跳过测试）、生词收藏（★，可只测收藏）、首页筛选（全部/未认识/错题/收藏）、错题一键导出分享、每日目标可调、连续打卡统计 |

## 页面与截图

| 首页（字母分组 + 右侧 A–Z 索引条） | 单词测试（选择题模式） |
|---|---|
| ![首页](docs/screenshots/01_home.png) | ![测试](docs/screenshots/02_quiz.png) |

| 深色模式（一键切换、全局生效） | 生词本（独立页面，可只测生词） |
|---|---|
| ![深色](docs/screenshots/08_home_dark.png) | ![生词本](docs/screenshots/09_favorites.png) |

| 单词详情（列表点进来，大号释义 + 四个操作） | 伴生模块：数据看板（独立 APK） |
|---|---|
| ![详情](docs/screenshots/10_word_detail.png) | ![伴生看板](docs/screenshots/11_companion.png) |

| 拼写测试（看中文写英文） | 拼写提示（首字母 + 字母数） |
|---|---|
| ![拼写](docs/screenshots/05_spell.png) | ![提示](docs/screenshots/07_hint.png) |

| 卡片背词（点击翻面） | 错题本（重做 / 导出 / 清空） |
|---|---|
| ![卡片](docs/screenshots/06_card.png) | ![错题本](docs/screenshots/03_wrongbook.png) |

| 数据看板（目标进度 + 7 天趋势） | 每日提醒通知（WorkManager 定时触发） |
|---|---|
| ![看板](docs/screenshots/04_dashboard.png) | ![通知](docs/screenshots/12_notification.png) |

| 艾宾浩斯复习看板（今日到期 + 记忆强度分布） | 演示：时间快进 2 天后自动到期 |
|---|---|
| ![复习](docs/screenshots/13_review.png) | ![快进](docs/screenshots/14_review_forward.png) |

| 伴生模块：每日精讲 · 在线例句 | 断网时自动降级为本地缓存 |
|---|---|
| ![在线](docs/screenshots/15_companion_dict_online.png) | ![降级](docs/screenshots/16_companion_dict_offline.png) |

## 功能说明

### 1. 首页 `MainActivity`
- 标题栏右侧「深色 / 浅色」按钮：一键切换深色模式
- 顶部统计副标题：`四级词库 N 词 · 错题 X 个 · 收藏 N 个 · 已认识 K 个 · 今日 X/目标 · 连续 N 天`
- 搜索框：可按英文或中文释义实时过滤
- **筛选栏**：全部 / 未认识 / 错题 / 收藏，点一下只显示对应词，可与搜索叠加；筛选为空时会给出对应提示文案
- 七个入口：导入词库 / 开始测试 / 错题本 / 数据看板 / 卡片背词 / 生词本 / 每日目标
- 单词列表：**按首字母 A–Z 分组**（非字母开头归到 `#`），分组标题右侧有分隔线，列表右侧有 A–Z 索引条
- 列表项：左侧 ☆/**★** 收藏星标，中间英文、音标、中文释义，右侧「发音」按钮
- 点击整行任意位置进入**单词详情页**（`WordDetailActivity`）

### 1.0 单词详情页 `WordDetailActivity`
- 从列表点任意单词进入，形成「列表 → 详情」的标准导航
- 大号单词（34sp）+ 音标 + 释义卡片，右上角显示「已认识 / 未认识」状态
- 四个操作：**听发音 / ☆收藏切换 / 标记为已认识（可取消）/ 用这个词测试自己**
- 「用这个词测试自己」只对当前单词出 1 题，干扰项仍从全词库随机抽

### 1.0 字母索引
- 列表按首字母分组，右侧竖排 A–Z 索引条（字母数少于 3 个时自动隐藏）
- 手指按下或滑动索引条即可跳到对应字母的第一组（`layoutManager.scrollToPositionWithOffset` 定位，稳定不抖动）

### 1.1 生词收藏与生词本
- 点列表左边的 ☆ 即可收藏，存入 `favorites.json`，再点变 ★ 取消
- 选「收藏」筛选可只看收藏的词；**长按「收藏」筛选按钮** = 只测这些收藏的词（不足 2 个会有 toast 提示）
- 首页「生词本」按钮进入**独立生词本页面** `FavoritesActivity`：顶部显示「共 N 个」，列出所有收藏词；点星标即移出生词本；点行弹详情，也可「移出生词本」
- 生词本底部：**「只测这些」** 直接对收藏词开测；**「清空生词本」** 二次确认后清空

### 2. 单词测试 `QuizActivity`（两种模式）
**选择题模式**
- 每次随机抽 10 题，每题 4 个选项（正确释义 + 3 个干扰项）
- 答对变绿；答错所选变红、正确项变绿，并提示「已自动加入错题本」

**拼写模式**（右上角「拼写模式」按钮切换）
- 给出中文释义，用户在输入框写出英文
- 比较时忽略大小写、空格、连字符（`history` / `History` 都算对）
- 拼错时显示你写的内容 + 正确答案，并自动加入错题本
- 键盘上点「完成」等同于点「提交答案」
- **提示按钮**：点「提示」显示首字母与字母总数（如 `首字母 W · 共 7 个字母` + `_ _ _ _ _ _ _`），每题只能用一次，用过按钮置灰，换题自动重置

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
- 「导出」：把错题整理成带序号、音标、释义的文本（含导出时间），走系统分享面板，可发到微信/邮件或直接复制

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

### 6.1 深色模式
- 主题本身是 `Theme.Material3.DayNight.NoActionBar`，颜色全部走 `@color/*` 资源 → `values/colors.xml`（浅色）+ `values-night/colors.xml`（深色）
- 首页标题栏右侧按钮一键切换，选择存入 `SharedPreferences`（`dark_mode`），`App.kt` 在 `Application.onCreate` 里用 `AppCompatDelegate.setDefaultNightMode` 生效，重开 App 仍是上次的模式
- 深色模式对首页、测试页、卡片页、错题本、数据看板、生词本全部页面生效（7 个布局 + 12 个 drawable + `BarChartView` / `WordAdapter` 的代码取色均已资源化，没有残留硬编码颜色）

### 6.2 异步加载与加载态
- 首页首次进入时，4545 词 JSON 的读取与解析放在 `Dispatchers.IO`，UI 线程不阻塞
- 协程挂在 `lifecycleScope` 上，页面销毁自动取消，不会内存泄漏
- 加载中显示 `ProgressBar`；加载失败或词库为空时显示错误文案，点一下即可重试
- 列表空态（筛选无结果 / 错题本空 / 生词本空）各有独立文案，不会出现一片空白

### 6.3 每日提醒（Notification + WorkManager）
- 首页第二排按钮下方有 **「⏰ 每日提醒」** 入口，点开可选 21:00 / 20:00 / 09:00 / 自定义时间 / 关闭提醒
- 选择时间后写入 `SharedPreferences`（`reminder_enabled` / `reminder_hour` / `reminder_minute`），并用 **WorkManager** 注册唯一的周期任务（`enqueueUniquePeriodicWork` + `UPDATE`，改时间不会叠加多条任务）
- `PeriodicWorkRequestBuilder<ReminderWorker>(24, HOURS)` + `setInitialDelay(millisUntilNext(hour, minute))`：首次按「距离下一个 HH:mm 的毫秒数」延迟，之后每 24 小时触发一次；`Calendar` 计算，时间已过则顺延到次日
- `ReminderWorker` 在后台执行：提醒关闭 → `Result.success()` 不干活；无通知权限 → 直接 `success()`（不重试、不报错）；否则发通知
- 通知内容是**动态的**：根据今日进度、错题数、连续天数拼标题与 `BigTextStyle` 正文（如「今天还没背单词 / 今日 0/30 个 · 错题 2 个待复习 / 点一下回来继续」），点击通知回到首页
- 通知走独立渠道 `daily_reminder`（`NotificationChannel`，应用启动时 `App.onCreate` 里 `ensureChannel`），用户可在系统设置里单独关掉，不影响其它通知
- **运行时权限**：Android 13+ 需要 `POST_NOTIFICATIONS`，首次开启提醒时用 `ActivityResultContracts.RequestPermission` 申请；无论用户允许还是拒绝，都会保存设置并继续排程（拒绝时不弹通知，功能其余部分照常）
- **权限降级**：没有权限时按钮文案会追加「· 无通知权限」，App 不崩溃、不重复骚扰，用户随时可以点击重新授权
- 调试/录屏用：菜单里有 **「发送测试通知（10 秒后）」**，用一个 `OneTimeWorkRequest` 延迟 10 秒触发，无需等到设定的时间点

### 6.4 艾宾浩斯遗忘曲线复习
**算法**（`ReviewStore.kt`）：每个学过的词在计划里有一条记录 `{stage, next, last, reviews}`。

- 复习间隔随阶段递增：**1 → 2 → 4 → 7 → 15 → 30 天**（`INTERVALS` 数组，下标就是阶段）
- 复习时「记住」→ `stage + 1`，下次时间 = 现在 + 新阶段的间隔；「忘记」→ 打回 `stage 0`，`next = 现在`，**立刻回到今日队列**
- 第一次接触一个词：`addIfAbsent` 排 1 天后复习；首次就答错的词直接进入今日队列
- 计划持久化在 `filesDir/review_plan.json`，字段带 `stage/next/last/reviews`，用户重装 App 前一直有效

**数据结构选型**：`LinkedHashMap<String, Entry>`（key 为小写英文），一次读写在 IO 线程完成；判定到期只需比较 `next <= now`，所以「今日待复习」是一次线性扫描，4545 词的规模下开销可忽略。

**接入点**（学一次就排一次复习）：
- 单词测试答对/答错 → `QuizActivity` 调 `recordReview(word, isCorrect)`
- 卡片背词「认识 / 不认识」→ `CardActivity` 同上
- 复习测试本身也是 `QuizActivity`（`review_only=true`），只抽到期词，答完继续推进阶段

**页面**（`ReviewActivity` + `ReviewViewModel`）：
- 三个 KPI：今日待复习 / 计划总词数 / 下次到期时间
- 记忆强度分布：第 0~5 阶段各多少词，带比例条
- 今日到期词列表（最多展示 30 条），每条标注当前阶段
- 「开始复习（N 个）」直接进入只含到期词的测试

**ViewModel 与异步**：到期计算（读计划 + 读 4545 词词库 + 匹配）全部在 `Dispatchers.IO` 完成，结果通过 `LiveData` 回到界面；Activity 重建不用重算，`ReviewViewModel` 用 `by viewModels()` 委托创建，首页和复习页共用同一套逻辑。

**演示模式**：复习页有「时间快进 1 天 / 重置演示时间」。快进只改变「判断到期用的当前时间」（`nowForDue()`），**不会写进数据文件**，所以演示完重置后数据完全正常——可以现场证明 1/2/4/7 天的间隔真的在生效。

**与通知联动**：`ReminderWorker` 触发时读 `ReviewStore.dueCount()`，有到期词时通知标题变成「今天有 N 个词该复习了」，正文带「待复习 N 个」，点击回到首页。

### 7. 词库与持久化
- 内置词库：`app/src/main/assets/words.json`，4545 词（大学英语四级，含音标与中文释义）
- 导入的词：`filesDir/imported_words.json`
- 错题本：`filesDir/wrong_book.json`
- 已认识：`filesDir/known_words.json`
- 收藏：`filesDir/favorites.json`
- 复习计划（艾宾浩斯）：`filesDir/review_plan.json`
- 学习统计与目标：`SharedPreferences`（`word_app`）
- `WordStore` 内置 `cachedAll` 内存缓存，避免每次都重新解析 4545 词 JSON

## 伴生模块：数据看板（`:companion`）

### 为什么是独立 APK
课程要求伴生模块「独立可运行 / 可独立演示」并且「读取或操作主 App 的数据」。因此它不是主 App 里的一个页面，而是**第二个 application module**：

- 独立包名 `com.example.iot_test.companion`、独立 Launcher 图标，单独安装后从桌面就能启动
- 不依赖主 App 的任何 Kotlin 类，只依赖一份 URI 契约 → 两个 App 真正解耦
- 主 App 未安装时也能启动，只是显示「读不到主 App 数据」的降级提示

### 数据是怎么打通的
主 App 注册了只读 `ContentProvider`（`WordDataProvider`），伴生模块用 `ContentResolver` 跨进程查询：

| URI | 内容 |
|---|---|
| `content://com.example.iot_test.provider/words` | 全部单词（内置 + 导入） |
| `content://com.example.iot_test.provider/wrong` | 错题本 |
| `content://com.example.iot_test.provider/fav` | 收藏的单词 |
| `content://com.example.iot_test.provider/known` | 已认识的单词 |
| `content://com.example.iot_test.provider/stats` | 统计：词库数、错题数、已认识、收藏、答题、正确率、今日、目标、连续天数、近 7 天 |

- Provider 设置 `android:exported="true"` + `android:readPermission="com.example.iot_test.permission.READ_DATA"`
- 该权限为 `normal` 级自定义权限，伴生模块在 Manifest 声明 `uses-permission`，安装即授予，无需运行时申请
- Provider 只实现 `query`，`insert/update/delete` 全部返回空 → 伴生模块**只读**，动不到主 App 的数据

### 伴生模块功能
- 四个 KPI 卡：词库总数、错题数、累计答题、正确率（含答对次数）
- **每日精讲（在线）**：`DictClient` 先用 `ContentProvider` 读主 App 错题本的词，再用 `HttpURLConnection` 请求 `https://api.dictionaryapi.dev/` 取音标 / 词性 / 英文释义 / 例句，按词写入 `filesDir/dict_cache.json`，点「换一个词」轮换错题词；**断网时自动回退缓存并变红提示**，无缓存时给出中文错误原因，错题为空时提示先去做测试，不白屏、不崩溃
- 今日目标卡：进度条 + 还差多少个 + 连续打卡天数
- 近 7 天练习趋势：自绘 `TrendChartView`（Canvas，无第三方图表库），深浅色自动适配
- 词汇状态分布：已认识 / 已收藏 / 未学习，并根据数据给出一条学习建议
- **导出 CSV**：统计汇总 + 近 7 天明细 + 错题清单 + 收藏清单，写入外部私有目录后用 `FileProvider` 分享到微信 / 邮件 / 文件管理器
- 加载态（ProgressBar）、错误态（可重试）、下拉刷新按钮

### 主 App 侧的关联入口
主 App 的「数据看板」页底部有 **「打开伴生看板（独立 App）」** 按钮，通过 `getLaunchIntentForPackage` 直接拉起伴生模块；未安装时 Toast 提示。Android 11+ 的包可见性在 `queries` 中声明了伴生模块包名。

## 项目结构

```
iot-test/
├── app/                                 # 主 App（2 学分）
│   └── src/main/
│       ├── assets/words.json            # 内置四级词库（4545 词）
│       ├── java/com/example/iot_test/
│       │   ├── App.kt                           # Application：深色模式 + 通知渠道 + 恢复提醒排程
│       │   ├── MainActivity.kt                  # 首页：列表 / 搜索 / 筛选 / 收藏 / 导入 / 入口 / 目标 / 主题切换
│       │   ├── WordDetailActivity.kt            # 单词详情页（列表 → 详情导航）
│       │   ├── QuizActivity.kt                  # 单词测试：选择题 + 拼写两种模式（含提示、只测收藏/单词）
│       │   ├── CardActivity.kt                  # 卡片背词（认识 / 不认识）
│       │   ├── FavoritesActivity.kt             # 生词本独立页面（只测生词 / 清空）
│       │   ├── WrongBookActivity.kt             # 错题本
│       │   ├── DashboardActivity.kt             # 数据看板（含目标与打卡、伴生模块入口）
│       │   ├── WordDataProvider.kt              # 对外暴露数据的 ContentProvider（伴生模块读它）
│       │   ├── Word.kt                          # 数据模型 en / phonetic / cn
│       │   ├── WordStore.kt                     # 词库、错题、已认识、收藏、统计、目标、深色模式
│       │   ├── WordAdapter.kt                   # 首页列表适配器（字母分组 + 词条两种 viewType）
│       │   ├── WrongAdapter.kt                  # 错题本适配器
│       │   ├── TtsHelper.kt                     # 系统 TTS 封装
│       │   ├── BarChartView.kt                  # 自绘柱状图
│       │   ├── NotificationHelper.kt            # 通知渠道 + 每日提醒通知封装（含权限判断）
│       │   ├── ReviewStore.kt                   # 艾宾浩斯复习计划：阶段推进 / 到期判定 / 演示偏移
│       │   ├── ReviewViewModel.kt               # 复习状态 ViewModel（IO 线程计算 + LiveData 回传）
│       │   ├── ReviewActivity.kt                # 复习看板：到期词 / 记忆强度分布 / 一键复习
│       │   ├── ReminderPrefs.kt                 # 提醒开关与时间的持久化
│       │   ├── ReminderScheduler.kt             # WorkManager 周期任务排程 / 取消 / 10 秒测试
│       │   └── ReminderWorker.kt                # 后台 Worker：判断开关与权限后发通知
│       └── res/
│           ├── layout/                          # 布局（含 item_letter_header 分组标题）
│           ├── drawable/                        # 卡片 / 输入框 / 按钮 / 选项 / 索引胶囊等背景
│           ├── values/                          # strings / colors（浅色色板）/ themes
│           └── values-night/                    # colors（深色色板）
└── companion/                           # 伴生模块（1 学分，独立 APK）
    └── src/main/
        ├── java/com/example/iot_test/companion/
        │   ├── CompanionMainActivity.kt         # 看板页面：KPI / 每日精讲 / 目标 / 趋势 / 建议 / 导出
        │   ├── CompanionDataClient.kt           # ContentResolver 读取主 App 数据 + URI 契约
        │   ├── DictClient.kt                     # 每日精讲：词典 HTTPS 请求 + 按词缓存回退
        │   ├── DictViewModel.kt                  # 联网状态：读错题 / 成功 / 失败降级（LiveData）
        │   └── TrendChartView.kt                # 自绘近 7 天趋势柱状图
        └── res/
            ├── layout/activity_companion_main.xml
            ├── xml/file_paths.xml               # FileProvider 导出路径
            ├── values/ values-night/            # 独立色板，适配深浅色
            └── mipmap-*/                        # 独立启动图标
```

## 运行步骤

1. Android Studio 打开工程根目录，等待 Gradle Sync 完成（会自动识别 `app` 和 `companion` 两个模块）
2. 启动一个 API 33 及以上的模拟器（或连真机）
3. 运行配置选 `app` 点 Run ▶️ 安装主 App；再切到 `companion` 点 Run ▶️ 安装伴生模块
4. 先打开主 App 背几个词 / 做一轮测试，再打开伴生模块看板，才有数据

也可以在命令行构建两个 APK：

```bash
# Windows：必须用 Android Studio 自带的 JDK
set JAVA_HOME=D:\android studio\jbr
gradlew.bat :app:assembleDebug
gradlew.bat :companion:assembleDebug
```

产物：

- 主 App：`app/build/outputs/apk/debug/app-debug.apk`
- 伴生模块：`companion/build/outputs/apk/debug/companion-debug.apk`

**安装顺序**：先装主 App（它定义了 `READ_DATA` 权限），再装伴生模块，权限才会自动授予。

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
- 深色模式是 App 内自己的开关（不改系统设置）；首次安装默认跟随系统深色设置，之后记住用户在 App 里的选择
- 文件选择器（系统组件）的显示语言跟随系统语言，其中 `Download` 是文件夹名本身，不会翻译
- 「收藏」筛选按钮的长按入口没有额外图标提示，只在首次长按且词数不足时用 toast 告知玩法

