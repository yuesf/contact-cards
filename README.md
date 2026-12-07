# 电话（contact-cards）

照着荣耀自带电话/联系人 App 的界面和交互，重写的一套独立实现。
不是反编译产物，是从零写的 Kotlin + 原生 View 工程，可直接编译安装。

- 包名：`com.yuesf.contactcards`　应用名：**电话**（早期叫「联系人卡片」，已改名）
- 桌面图标：自适应图标，**绿底渐变** + 白色听筒（`mipmap-anydpi-v26/33`），
  绿色不是取 App 调色板，而是**反算到系统原版图标的实测色**（原版主体 `#5BC76D`），
  另带单色层给 Android 13+ 主题图标用
- 技术栈：Kotlin 2.0.21 / AGP 8.7.3 / minSdk 26 / targetSdk 34 / View 体系（无 Compose）
- 产物：`contact-cards.apk`（debug 签名，装在真机上跑过）
- **打开就停在「电话」页**（通话记录 + 数字键盘），和原版一致

## 截图

| 电话（默认页） | 输入号码 | 收起键盘 | 双卡拨号键 | 卡标识 | 联系人 | 详情 | 收藏 |
|---|---|---|---|---|---|---|---|
| ![](screenshots/01-电话-通话记录.png) | ![](screenshots/02-电话-输入号码.png) | ![](screenshots/06-电话-收起键盘.png) | ![](screenshots/14-双卡-双拨号键.png) | ![](screenshots/16-双卡-卡标识.png) | ![](screenshots/03-联系人列表.png) | ![](screenshots/04-详情卡片.png) | ![](screenshots/05-收藏.png) |

## 已实现的功能

- **电话页（默认）**：上半部分是通话记录，下半部分是数字键盘面板；未接来电红字、呼入/呼出带头图标、
  号码按「号首 + 尾 4 位」分组（`021 3834 6281` / `0597 309 7756` / `400 182 5555`）、
  VoLTE 通话在副标题前挂灰色 `HD` 小方块、**双卡时在副标题前标出这通电话走的哪张卡（`卡1` / `卡2`）**、
  右侧日期与 ⓘ 详情入口
- **输入号码**：标题切换成大号号码（居中，右上角三点同时隐藏），列表切成「号码匹配」结果，命中的数字段染蓝。
  数据源是**通讯录 + 通话记录两路一起**：通讯录命中显示「姓名 + 号码」，通话记录里通讯录没有的号码显示「号码 + 归属地」。
  匹配只做**连续包含**、不做跳字；姓名按**全拼的 T9 串**做子串匹配（见下面「匹配规则」一节）
- **键盘**：3×4 键位带字母标注，`1` 键下方是语音信箱小图标（两个圈，不是字母），`*`/`0`/`#` 带 (P)/+/(W)，
  绿色拨号键、退格（长按清空）；**左下九宫格按钮是「收起拨号盘」**——点一下键盘整块消失、通话记录铺满，
  右下角浮出 48dp 白色圆形按钮（`展开拨号盘`）再点回来，号码和匹配结果全程保留
- **双卡**：底部拨号键从「一个绿圆」变成**两个绿色胶囊**，各自固定一张卡（写运营商名 + `HD` 标，
  尺寸对齐原版 127×47dp / 间距 19dp / 整体居中），**点哪个就用哪张卡拨出去**，不再问也不用切
- **直接拨号**：输入号码后按胶囊直接发起通话（`ACTION_CALL`），不再跳系统拨号页；
  通话记录、匹配列表、详情页拨号时若为双卡会先问一句用哪张卡
- **联系人列表**：按拼音全拼分组（`#` 组在最前），中英混排顺序与系统通讯录一致，
  A–Z 索引条可拖动跳转、当前分组字母高亮成蓝色，分组标题悬浮
- **搜索**：按姓名、全拼、首字母、号码实时过滤，搜索时隐藏「群组 / 我的名片」入口
- **详情页**：大头像 + 姓名 + 分段圆角卡片（号码卡带「拨打 / 短信」两个动作，铃声卡占位）
- **收藏**：详情页可切换收藏状态，写回系统通讯录；收藏页按通话频次补出「常用」
- **编辑 / 更多**：调起系统联系人编辑器、分享联系人文本
- **头像**：有照片直接加载（圆形裁剪），没有照片取**姓名最后一个汉字** + `name.hashCode() % 8` 取色

## 未实现（和原版的差距）

| 原版能力 | 状态 |
|---|---|
| 群组、我的名片 | 只有入口，点了弹提示 |
| 号码归属地（详情页副标题） | 通话记录里的归属地直接用系统 provider 的 `geocoded_location`，**不用离线号段库**；详情页仍只显示「手机」这类号码类型，缺「手机 - 安徽安庆 移动」 |
| 号码标注库（黄页） | 原版匹配列表里的「广荣百货店」「酱柏年酒业」「骚扰电话\|已被您标记」来自荣耀的号码标注库，本实现只有 provider 的归属地（`江苏南京`、`上海`）。也正因为有这层过滤，原版列出的纯号码项比本实现少 |
| 收藏页置顶条 | 原版顶部有一条不带副标题的置顶收藏（杨翠），下面是「常用」分组；本实现只有「常用」一档 |
| 通话记录合并（同一号码连续通话折叠成一条带次数） | 未做，逐条平铺（最多 300 条） |
| 去电/挂断界面 | 用系统的 `InCallActivity`，本实现不自绘 |
| 双卡下的拨号偏好（每次询问 / 记住上次用哪张） | 未做：键盘上「一个键固定一张卡」，不需要偏好；列表/详情页每次都问 |
| 名片扫描、RCS 状态、车机版、桌面卡片 | 未做（原件里是 200+ 类的独立模块） |
| 沉浸式状态栏、毛玻璃动效 | 未做 |

## 目录结构

```
app/src/main/java/com/yuesf/contactcards/
├── MainActivity.kt              三 tab 容器 + 电话页（通话记录 / 输入匹配 / 键盘）+ 列表 + 搜索
├── ContactDetailActivity.kt     详情页，按 mimetype 拼卡片
├── data/
│   ├── Contact.kt               联系人模型（首字母、全拼排序键、展示号码、匹配规则）
│   ├── ContactRepository.kt     Contacts + Phone + Email 三表读取与排序
│   └── CallLogRepository.kt     通话记录读取，用号码后 7 位反查联系人
├── ui/
│   ├── ContactAdapter.kt        列表适配器（特殊行 / 分组头 / 联系人行）
│   ├── CallLogAdapter.kt        通话记录行（未接红字、呼入/呼出图标、HD 标识、日期）
│   ├── FavoriteAdapter.kt       收藏/常用列表行
│   ├── MatchAdapter.kt          输入号码时的匹配行（数字段染色）
│   ├── StickyHeaderDecoration.kt 悬浮分组头
│   ├── ContactDividerDecoration.kt 与姓名左对齐的分隔线
│   └── AlphabetIndexBar.kt      右侧字母条（自绘 View，当前字母高亮）
└── util/
    ├── Pinyin.kt                全拼（pinyin4j）/ 首字母 / T9 码
    ├── PhoneNumbers.kt          号码归一化、后 7 位匹配键、号首 + 尾 4 位分组
    └── Avatars.kt               字母头像（取末字）与照片加载
```

## 几个值得记的实现点

### 1. 中文排序：Collator 排不了中英混排，必须自己算全拼

第一版用 `android.icu.text.Transliterator("Han-Latin")` 取拼音，真机实测**批量转写 196 个姓名花了 11.9 秒**，首屏一直空白。

第二版换成「给 23 个拼音首字母各放一个边界汉字，用中文 Collator 比较判断落点」，快是快了（20ms），
但**排不了中英混排**：`java.text.Collator` 和 `android.icu.text.Collator`（含 `zh-u-co-pinyin`、`PRIMARY` 强度）
都会把汉字整块排在拉丁字母之后，结果是「阿里 安爸 安装 Amandi」。

最终方案是 **pinyin4j 2.5.1 取全拼做排序键**：

```kotlin
val sortKey: String by lazy { Pinyin.fullOf(name) }   // 汉字转全拼，字母原样小写
else -> a.sortKey.compareTo(b.sortKey)                // 中文、英文统一按这个键比
```

现在的顺序是「58安居客中介 → 阿里陈子豪 → Amandi Kulasinghe → 安爸 → 安装净水器 → Anne Wijethunga」，
同一个排序键还顺带支持了全拼搜索（输入 `anba` 找「安爸」）和 T9。

### 2. 卡片是「分段圆角」而不是 CardView

原版用 `card_layout_top/middle/bottom_background` 三段 drawable 拼卡片，多个字段共用一个容器时不会断角。
这套实现简化成「一个信息组一张卡」，背景统一 `bg_card.xml`（12dp 圆角、白底、10dp 外边距），
在卡片数量多、需要合并成一张时，仍建议照原版做分段背景。

### 3. 通话记录：荣耀这套 provider 挑列

`CallLog.Calls` 的标准列不能照抄。实测 `content://call_log/calls`：

```
projection = _id:number:name:type:date:duration:geocoded_location:features   ✅
projection 里带 cached_name / contact_id                                     ❌ Invalid column
```

`features` 是 API 30 才有的列，所以按版本动态追加。VoLTE 标识就在这一列里：

```kotlin
private const val FEATURE_HD_CALL = 1 shl 6          // = 64
hasHd = features and FEATURE_HD_CALL != 0
```

联系人反查是自己做的：把通讯录号码取后 7 位建索引，再用通话记录号码的后 7 位去撞，
命中就能从通话记录跳到对应联系人详情。归属地也不用离线号段库——`geocoded_location`
（如「江苏南京 联通」）系统已经给好了。

### 4. 电话页不是「一个拨号盘」，是两态 + 键盘可收起

同一个页面两种状态，靠 `dialBuffer` 是否为空切换：

| 状态 | 标题 | 主体 |
|---|---|---|
| 空 | 「电话」30sp bold + 右上三点 | 通话记录（未接红字 / 呼入呼出图标 / HD 标识 / 日期） |
| 有输入 | 大号号码居中（标题和三点一起让位） | 号码匹配列表（命中数字染蓝） |

键盘面板独立于这两态，可收起（`keypadCollapsed`）。收起行为是照原版实测的：

- 键盘整块 `GONE`，通话记录铺满，**号码和匹配结果都留着**，不清空输入；
- 右下角浮出 48dp 白色圆形按钮（`bg_keypad_fab.xml` + `elevation 6dp`），点击展开；
- 收起状态**跨页签保持**，切到联系人再回来还是收起的；
- 悬浮按钮只在电话页可见，切到别的页签自动隐藏；
- 「展开拨号盘」的实测坐标 `[897,2074][1019,2196]`，本实现逐像素一致。

> 键盘左下那颗点阵按钮在原版是**收起拨号盘**（`content-desc="收起拨号盘"`，点击区 = 1/3 格
> `[46,2035][375,2209]`），不是 T9 输入法切换。早期版本把它当「数字大 / 字母大」切换是错的，已删。

### 5. 截图比色是个坑：P3 广色域会把颜色「洗淡」

用 `adb shell screencap` 比对颜色时，本实现（普通第三方 App）的红/绿/蓝永远比原版淡一档，
但灰、白、黑完全一致。验证下来这不是取色错了，而是**色彩空间**：

- 本实现的窗口以 Display P3 渲染，系统把 sRGB 资源值转成 P3 数值（色度等价、屏幕上看不出差别）；
- `screencap` 抓到的帧没带色彩描述文件，被当 sRGB 解读，于是所有彩色都显得降了饱和。

三个样本的 sRGB→P3 数值转换与原版/本实现实测差值**逐位吻合**：

| 资源色 | 本实现截图 | sRGB→P3 预测 |
|---|---|---|
| `#D84B40` | `(200,85,71)` | `(200,85,71)` |
| `#5ABF60` | `(117,189,107)` | `(117,189,107)` |
| `#007DFF` | `(54,123,246)` | `(54,123,246)` |

所以**颜色值按原版截图直接取就是对的**，不要为了对齐截图去反向补偿，那样屏幕上反而会偏。
比色只比灰阶，彩色的差异一律先按这个公式换算再判。

### 6. 键盘匹配：两路数据源 + 只做连续包含（全是真机试出来的）

一开始只查了通讯录，结果原版里那些「只有号码没有姓名」的项（`0512 6554 1184 江苏苏州`）一条都不出现。
用原版逐个输入对照，试出来的规则是：

| 维度 | 结论 | 怎么试出来的 |
|---|---|---|
| 数据源 | 通讯录 + 通话记录**一起查** | `5564` 只命中「安爸 152 5564 3145」，而安爸**从未通过话**（`call_log` 里查无此号），说明通讯录确实在查；同时 `126` 又列出了通话记录里的号码，说明两路都查 |
| 号码匹配 | 只做**连续包含**，不做跳字 | 输入 `154` 时 `152 5564 3145`（1→5→4 顺序存在但不连续）**不出现**；做过跳字匹配的版本会从 6 条涨到几十条，全是噪音 |
| 姓名匹配 | 全拼转 T9 后的**子串**，不是首字母前缀 | 输入 `22` 命中「蔡森林」（caisenlin → 224736…）、「豹」（bao → 226），但**不命中「安爸」**——按首字母拼（ab → 22）就解释不了；输入 `26` 命中「张智博」（zhang → 94264，含 AN）|
| 排序 | 通讯录在前（拼音序），通话记录在后（时间倒序） | 原版 `154` 是「阿里陈子豪、梁中甲」在前，`021 5416` 系列在后 |
| 去重 | 只按**实际显示出来的那个号码**去重 | 早先按「联系人的全部号码」去重，把同人名下的其它号码一起吞了 |

还有一个坑：数据层原来 `LIMIT = 300`，而 `021 5416 3298` 这类旧记录排在 5705 条里的第 3109 位，
被截掉后输入 `154` 就搜不到。现在**数据层读全量、列表只渲染最近 300 条**
（`CALL_LOG_DISPLAY_LIMIT`），匹配走全量。

> 原版那层还有一个我们没有的东西：**号码标注库**。它给出的副标题是「广荣百货店」「酱柏年酒业」
> 「骚扰电话|已被您标记」，不是通话记录的 `geocoded_location`。所以原版列出的纯号码项更少、信息更足；
> 本实现用通话记录近似，结果会多一些、副标题只有归属地。

### 7. 双卡：`subscription_id` 的语义两头不一样

通话记录不存「哪张卡」。标准做法是查 `phone_account_id`（`PhoneAccountHandle` 的 id），
但**荣耀那套 provider 不认这一列**，直接 `Invalid column phone_account_id`（`content query` 实测报错）。
它认的是 `subscription_id`：

```bash
$ adb shell content query --uri content://call_log/calls --projection "subscription_id"
Row: 0 subscription_id=0
Row: 1 subscription_id=0
Row: 2 subscription_id=1
```

分布 **3254 : 2451**，正好是两张卡。坑在于这个字段的含义不统一：

| ROM | 存的东西 | 值 |
|---|---|---|
| AOSP / StepX | subscriptionId | 通常 1、2 |
| 荣耀 MagicOS | **卡槽下标** | 0、1 |

只看单条记录分不出来。所以读完整个 cursor 再看值域：**最大值落在 `0 until 卡数` 里就当槽位用，
否则按 subId 去订阅表里查**（`CallLogRepository.resolveSimSlots`）。

这条规则是被实测打出来的：先前一律当 subId 解析，荣耀上 `subscription_id=1` 被认成
「subId 为 1 的那张卡」——正好是卡槽 0 的联通，于是整屏全标成卡1，翻三屏都见不到卡2。
改成先判值域之后，首屏立刻出现 `卡2`。

标签样式用的是细描边小圆角框 + 7sp 灰字，和实心灰的 `HD` 方标区分开，避免两个方块连成一片。

### 8. 双卡拨号键：不接管通话就用不上指定的卡

原版双卡时底部是**两个胶囊**（左联通右移动），一个键对应一张卡。尺寸实测：
左胶囊 `x 193–515`、右胶囊 `x 564–886`、`y 2062–2181` → **127×47dp，间距 19dp，整体水平居中**
（1080×2400 @408dpi，2.55 px/dp）。

> 先踩过一次：拿 1080×2670 @520dpi 的机器按 3.25 换算成 99×37dp，做出来明显小一圈。
> **量 dp 之前先确认当前连的是哪台机**，两台机差 25% 看着只是「稍微小一点」，实际全错。

指定卡靠 `EXTRA_PHONE_ACCOUNT_HANDLE`，但 `TelecomManager.getCallCapablePhoneAccounts()`
是 @SystemApi，普通应用拿不到列表，只能按 AOSP 固定组件名自己构造：

```kotlin
PhoneAccountHandle(
    ComponentName("com.android.phone", "com.android.services.telephony.TelephonyConnectionService"),
    subscriptionId.toString(),
)
```

`EXTRA_PHONE_ACCOUNT_HANDLE` 常量本身也是 @SystemApi（取不到），值写死为
`"android.telecom.extra.PHONE_ACCOUNT_HANDLE"`。传给 `ACTION_CALL` 实测生效 ——
点「中国移动」拨出后，`dumpsys telecom` 里 `Target PhoneAccount ... (CMCC)`，通话记录标 `卡2`；
点「中国联通」则是 `(China Unicom)` / `卡1`。

没给 `CALL_PHONE` 权限时自动退回 `ACTION_DIAL`（跳系统拨号页），不会点了没反应。

## 实测性能（本机 196 个联系人）

| 阶段 | 耗时 |
|---|---|
| Phone 表查询 | 37 ms |
| Email 表查询 | 6 ms |
| Contacts 表查询 | 35 ms |
| 拼音全拼 + 排序 | ~40 ms |
| 通话记录全量（本机 5705 条） | 与上面几项同在一个后台线程里，列表只渲染最近 300 条 |
| 冷启动到列表可见 | < 1.2 s（`am start -W` TotalTime 1107ms，含全量通话记录查询） |

## 版本控制

本工程是一个**独立的 Git 仓库**（与 `honor-contacts-app` 调研目录、`android-remote-control` 等互不相干），主分支 `main`。

入库内容：源码、资源、Gradle 配置、README、`screenshots/` 截图。
不入库：`build/`、`.gradle/`、`.kotlin/`、`local.properties`（含本机 SDK 路径）、`*.apk`（构建产物，随时可重新生成）。
`.gitattributes` 把换行符固定下来——`gradlew` 强制 LF，否则在 Linux/macOS 上跑不起来。

```bash
git log --oneline            # 查看历史
git tag -l                   # 查看版本标签
git checkout -b feat/xxx     # 开分支做新功能
```

## 构建与安装

```bash
# 本机必须显式指定 JDK 21（用户级 gradle.properties 把 java home 钉在 JDK 8，
# 不指定会报 "This build uses a Java 8 JVM"；Studio 自带 JBR 是 JDK 25，Gradle 8.10.2 不支持）
./gradlew -Dorg.gradle.java.home=D:/Java/jdk-21 :app:assembleDebug

adb install -r app/build/outputs/apk/debug/app-debug.apk
# 首次运行需要通讯录 + 通话记录 + 电话状态权限；调试时可直接授予
adb shell pm grant com.yuesf.contactcards android.permission.READ_CONTACTS
adb shell pm grant com.yuesf.contactcards android.permission.WRITE_CONTACTS
adb shell pm grant com.yuesf.contactcards android.permission.READ_CALL_LOG
# 双卡标识要用：不给也能跑，只是列表不标「卡1/卡2」
adb shell pm grant com.yuesf.contactcards android.permission.READ_PHONE_STATE
# 直接拨号要用：不给会退回跳系统拨号页
adb shell pm grant com.yuesf.contactcards android.permission.CALL_PHONE
```

## 视觉参数（逐项从原版截图量出来的）

量法：两台截图同为 1080×2400（density 408，2.55 px/dp），同一元素取墨迹包围盒比像素，差值控制在 ±2px 内。

| 项 | 值 |
|---|---|
| 页面底色 / 列表底色 | `#F2F3F6` / `#FFFFFF` |
| 主文字 / 次要文字 / 三级文字 | `#191919` / `#8C8C8C` / `#666666` |
| 强调色（导航选中、索引高亮、收藏星） | `#3B6DF6` |
| 导航未选中文字与图标 | `#616162` |
| 未接来电红 / 拨号键绿 | `#D84B40` / `#5ABF60` |
| 分隔线 | `#CCCCCC`，0.6dp，联系人行左缩进与姓名对齐 |
| 页面标题（电话 / 联系人 / 收藏） | 30sp bold，左边距 24.5dp |
| 联系人页人数 | 15sp `#8C8C8C` |
| 搜索框 | 高 36dp，左右边距 22dp，圆角 18dp |
| 通话记录行高 | 64dp；号码 16sp medium；副标题 14sp；日期 14sp；ⓘ 26dp |
| 通话记录左缩进 | 16.5dp，类型图标 17dp、与首行文字顶对齐（非行内居中） |
| HD 徽标 | 11×11dp、圆角 2dp、底色 `#9F9F9F`、白字 6sp、右侧间距 6dp |
| 联系人行高 / 头像 | 64dp / 40dp（头像字号 20sp） |
| 联系人姓名 / 常用页副标题 | 16sp / 12sp |
| 分组标题 | 48dp 高、18sp bold、底对齐、左缩进 24.5dp |
| 右侧字母索引 | 14.5dp，当前分组 `#3B6DF6`，其余 `#666666` |
| 详情头像 / 姓名 | 96dp / 28sp bold |
| 详情卡片主标题 / 副标题 | 18sp / 12sp，卡片圆角 12dp、间距 12dp |
| 详情底栏 | 50dp 高、底色 `#F2F3F6`、三按钮竖排（图标 24dp 上、文字 13sp 下） |
| 键盘面板 | 顶部圆角 20dp、底色 `#F2F3F6`，内边距上 14dp / 下 16dp，键位行高 72dp |
| 键位三列 | 左右各留 18dp，三列等分居中（列中心 81 / 212 / 343dp，间距 131dp） |
| 数字 / 字母 | 26sp `#191919` / 10.5sp `#666666` |
| 拨号圆键 | 直径 66dp、纯色绿、白色听筒 32dp |
| 收起拨号盘点阵按钮 | 15×19.6dp（实测 38×50px），10 点、点直径 8px、行距 14px，点击区 = 1/3 格 |
| 展开拨号盘悬浮按钮 | 48dp 白圆 + elevation 6dp，距内容区右/下各 24dp，实测 `[897,2074][1019,2196]` |
| 底部导航 | 56dp 高、底色 `#F2F3F6`（与键盘面板同色连成一片，无分隔线），左右各 24dp，图标 24dp、文字 10sp |

### 图标形态（原版不是「选中只换色」，是换图形）

| 位置 | 未选中 | 选中 |
|---|---|---|
| 电话 | 线框听筒 `ic_nav_phone_outline` | 实心听筒 `ic_nav_phone`（笔画 strokeWidth 2，外框 51px @24dp） |
| 联系人 | 线框：前面一个人圆头 + 圆肩，后一个人只露「月牙头 + 右肩弧」 | 实心 `ic_nav_contacts_filled` |
| 收藏 | 描边星、圆角转折 | 实心星 |

其它量出来的细节：`1` 键下方是「两个圈 + 底横线」的语音信箱图标（不是字母 `QZ`）；
九宫格按钮是 **10 个点**（3×3 + 第 4 行居中一点，不是 9 点）；分组图标是线框两个人；
通话类型图标是「听筒 + 箭头」（呼出箭头朝右上、呼入朝左下），未接来电不画图标只染红字。

> 键盘不是左偏：早期误测成「三列 111dp 从 16dp 起排、右侧留 74dp」，重测发现原版是**居中**的
> （列中心 82.7 / 211.8 / 340.4dp，等距 129dp），已按居中还原。
