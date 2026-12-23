# 更新日志（CHANGELOG）

版本号规则：`主版本.次版本.修订号`，功能新增升次版本，修复升修订号。
主 App 与伴生模块的 `versionName` 保持一致。

## v1.3.0 — 2026-12-23

这一版把伴生模块的联网能力从"每日一言"改为**与背单词强相关的「每日精讲 · 在线例句」**：联网取的是主 App 错题本里单词的英文释义与例句。主 App 依旧零网络请求。

### 新增：伴生模块「每日精讲 · 在线例句」（联网）
- 新增 `DictClient`：先用 `ContentProvider` 读主 App 的错题本词条，再用 `HttpURLConnection`（未引入 Retrofit / OkHttp）请求 `https://api.dictionaryapi.dev/api/v2/entries/en/{word}`，解析音标 / 词性 / 英文释义 / 例句，6 秒连接与读取超时
- 按词缓存进 `filesDir/dict_cache.json`：`Entry` 含 `word/phonetic/partOfSpeech/definition/example/savedAt`
- 新增 `DictViewModel`（`AndroidViewModel` + `MutableLiveData` + `viewModelScope` + `Dispatchers.IO`）：先取错题词列表，再查当前词；状态分为 **读取错题 / 在线成功 / 断网回退缓存 / 无缓存报错 / 错题为空** 五种
- 看板顶部「每日精讲 · 在线例句」卡片：单词 + 音标 + 词性 + 英文释义 + 斜体例句 + 状态行（`在线查询成功 · 时间 · 第 n/N 个`），右侧「换一个词」循环切换错题词
- 词未被词典收录时单独给出中文提示「词典未收录该词，换一个试试」；断网且无缓存时异常翻译成中文（无法解析域名 / 连接超时 / 连接失败 / 网络读取失败）
- 错题本为空时提示「主 App 还没有错题，先去做一轮测试」，不空白、不崩溃
- Manifest 增加 `INTERNET` 与 `ACCESS_NETWORK_STATE`（普通权限，安装不弹窗）；主 App 不声明 `INTERNET`

### 移除
- 删除 `QuoteClient` / `QuoteViewModel` 与「每日一言」卡片（与原需求关联性弱，被「每日精讲」替代）

### 变更
- 版本号升至 **1.3.0 / versionCode 4**（主 App 与伴生模块保持一致）

## v1.2.0 — 2026-12-23

这一版为伴生模块补上真实联网能力（课程要求「增强版必须能联网」），主 App 保持运行期零网络请求。

### 新增：伴生模块「每日一言」（联网）
- 新增 `QuoteClient`：用 `HttpURLConnection`（未引入 Retrofit / OkHttp）请求 `https://v1.hitokoto.cn/`，5 秒连接 / 读取超时，成功后把结果写入 `filesDir/quote_cache.json`
- 新增 `QuoteViewModel`（`AndroidViewModel` + `MutableLiveData` + `viewModelScope` + `Dispatchers.IO`），状态分为 **加载中 / 在线成功 / 断网回退缓存 / 无缓存报错** 四种
- 看板顶部新增「每日一言 · 在线」卡片，含「换一条」按钮；状态行显示「在线获取成功 · 时间」或红字「网络不可用，显示缓存 · 时间」
- 断网且无缓存时，异常被翻译成中文（无法解析域名 / 连接超时 / 连接失败 / 网络读取失败），界面不白屏、不崩溃
- Manifest 增加 `INTERNET` 与 `ACCESS_NETWORK_STATE`（均为普通权限，安装不弹窗）；主 App 不声明 `INTERNET`，运行期仍然零联网
- 依赖补充 `lifecycle-viewmodel-ktx` / `lifecycle-livedata-ktx` / `activity-ktx`

### 变更
- 版本号升至 **1.2.0 / versionCode 3**（主 App 与伴生模块保持一致）

## v1.1.0 — 2026-12-18

这一版把课程设计要求的四项硬能力一次性补齐，并新增艾宾浩斯复习模块。

### 新增：艾宾浩斯遗忘曲线复习
- 新增 `ReviewStore`：每个学过的词记录 `stage`（0~5）与下次到期时间，复习间隔 **1 → 2 → 4 → 7 → 15 → 30 天**
- 复习「记住」→ 阶段 +1、按新阶段排下次时间；「忘记」→ 打回第 0 阶段并**立即**回到今日队列
- 新增 `ReviewActivity` 复习看板：今日待复习 / 计划总词数 / 下次到期、记忆强度分布（6 段比例条）、到期词列表
- 测试与卡片背词全部接入：答一题、翻一张卡就推进复习阶段
- 复习页内置「时间快进 / 重置」演示开关，只改判断时间、不改数据文件

### 新增：ViewModel 与异步
- 新增 `ReviewViewModel`（`AndroidViewModel` + `MutableLiveData` + `viewModelScope`）
- 到期计算（读计划 + 解析 4545 词词库 + 匹配）全部在 `Dispatchers.IO`，界面通过 LiveData 接收

### 新增：每日提醒（WorkManager + 通知）
- 新增 `ReminderWorker` / `ReminderScheduler`：`PeriodicWorkRequest` 24 小时周期任务，`setInitialDelay` 精确到设定的 HH:mm
- 新增 `NotificationHelper`：独立通知渠道 `daily_reminder`，文案根据今日进度 / 到期复习数 / 错题 / 连续天数动态生成
- **运行时权限**：Android 13+ 首次开启时申请 `POST_NOTIFICATIONS`；拒绝后按钮标注「无权限」，App 不崩溃、功能其余部分照常
- 菜单内置「发送测试通知（10 秒后）」，便于演示与录屏

### 新增：伴生模块（P2 数据看板，独立 APK）
- 新增独立 application module `:companion`，独立包名 `com.example.iot_test.companion`、独立图标，可单独启动
- 主 App 新增 `WordDataProvider`（ContentProvider），暴露 words / wrong / fav / known / stats 五个只读 URI，受 normal 级自定义权限保护
- 伴生模块用 `ContentResolver` 跨进程读取，自绘 `TrendChartView` 展示近 7 天趋势，支持 **CSV 导出 + FileProvider 分享**
- 主 App 看板底部新增「打开伴生看板」入口，`queries` 声明包名解决 Android 11+ 包可见性

### 新增：单词详情页
- 新增 `WordDetailActivity`，列表点击进入详情（大号释义 + 发音 / 收藏 / 标记已认识 / 单词语测），形成标准「列表 → 详情」导航

### 改进
- 首页词库解析改为协程异步加载，补齐加载态、错误态与点击重试
- 首页新增「📚 待复习 N」与「⏰ 每天 HH:mm」两个状态按钮

## v1.0.0 — 2026-11-12 ~ 2026-11-27

首个可用版本。

- 内置大学英语四级词库 4545 词（`assets/words.json`），支持 SAF 导入自定义词库
- 单词测试：选择题 / 拼写两种模式，拼写带首字母 + 字母数提示
- 卡片背词：认识 / 不认识，已认识词不再出现在测试抽题池
- 错题本：自动收录、单条移除、清空、只重做错题、导出分享
- 生词收藏 + 独立生词本页面（只测生词 / 一键清空）
- 首页筛选（全部 / 未认识 / 错题 / 收藏）、搜索、A–Z 字母索引分组
- 数据看板：词库数、错题数、累计答题、正确率、今日目标进度、连续打卡、近 7 天趋势柱状图
- 每日目标可调（10 / 20 / 30 / 50）
- 系统 TTS 发音（en-US，语速 0.85）
- 深色模式：一键切换并持久化，全部页面与自绘 View 适配