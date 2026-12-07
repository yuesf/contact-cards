# 联系人卡片（contact-cards）

照着荣耀自带联系人 App 的界面和交互，重写的一套独立实现。
不是反编译产物，是从零写的 Kotlin + 原生 View 工程，可直接编译安装。

- 包名：`com.yuesf.contactcards`　应用名：联系人卡片
- 技术栈：Kotlin 2.0.21 / AGP 8.7.3 / minSdk 26 / targetSdk 34 / View 体系（无 Compose）
- 产物：`contact-cards.apk`（6.7 MB，debug 签名，装在真机上跑过）
- **打开就停在「电话」页**（通话记录 + 数字键盘），和原版一致

## 截图

| 电话（默认页） | 输入号码 | 联系人 | 详情 | 收藏 |
|---|---|---|---|---|
| ![](screenshots/01-电话-通话记录.png) | ![](screenshots/02-电话-输入号码.png) | ![](screenshots/03-联系人列表.png) | ![](screenshots/04-详情卡片.png) | ![](screenshots/05-收藏.png) |

## 已实现的功能

- **电话页（默认）**：上半部分是通话记录，下半部分是数字键盘面板；未接来电红字、呼入/呼出带头图标、
  号码按 3-4-4 分组、右侧日期与 ⓘ 详情入口
- **输入号码**：标题切换成大号号码（居中），列表切成「号码匹配」结果，命中的数字段染蓝；
  匹配规则同原版——号码包含优先，其次跳字匹配（`126` 能命中 `0512 6554 1184`），再按姓名 T9 首字母
- **键盘**：3×4 键位带字母标注，`*`/`0`/`#` 带 (P)/+/(W)，绿色拨号键、退格（长按清空）；
  左下九宫格按钮在「数字大」和「字母大」两种样式间切换
- **联系人列表**：按拼音首字母分组（`#` 组在最前），A–Z 索引条可拖动跳转，分组标题悬浮
- **搜索**：按姓名、首字母、号码实时过滤，搜索时隐藏「群组 / 我的名片」入口
- **详情页**：大头像 + 姓名 + 分段圆角卡片（号码卡带「拨打 / 短信」两个动作，铃声卡占位）
- **收藏**：详情页可切换收藏状态，写回系统通讯录；收藏页同步展示
- **编辑 / 更多**：调起系统联系人编辑器、分享联系人文本
- **头像**：有照片直接加载（圆形裁剪），没有照片用姓名首字 + 名字哈希取色

## 未实现（和原版的差距）

| 原版能力 | 状态 |
|---|---|
| 群组、我的名片 | 只有入口，点了弹提示 |
| 号码归属地（详情页） | 通话记录里的归属地直接用系统 provider 的 `geocoded_location`，**不用离线号段库**；联系人详情页仍只显示号码类型 |
| 拼音全拼搜索（输入 `anba` 找安爸） | 列表搜索只支持首字母与姓名子串；拨号盘支持 T9（`22` 找安爸），但只到首字母级别 |
| 通话记录合并（同一号码连续通话折叠成一条带次数） | 未做，逐条平铺（最多 300 条） |
| 去电/挂断界面、双卡选择 | 未做，拨号走系统 `ACTION_DIAL` |
| 名片扫描、RCS 状态、车机版、桌面卡片 | 未做（原件里是 200+ 类的独立模块） |
| 沉浸式状态栏、毛玻璃动效 | 未做 |

## 目录结构

```
app/src/main/java/com/yuesf/contactcards/
├── MainActivity.kt              三 tab 容器 + 电话页（通话记录 / 输入匹配 / 键盘）+ 列表 + 搜索
├── ContactDetailActivity.kt     详情页，按 mimetype 拼卡片
├── data/
│   ├── Contact.kt               联系人模型（首字母、展示号码、匹配规则）
│   ├── ContactRepository.kt     Contacts + Phone + Email 三表读取与排序
│   └── CallLogRepository.kt     通话记录读取，用号码后 7 位反查联系人
├── ui/
│   ├── ContactAdapter.kt        列表适配器（特殊行 / 分组头 / 联系人行）
│   ├── CallLogAdapter.kt        通话记录行（未接红字、呼入/呼出图标、日期）
│   ├── MatchAdapter.kt          输入号码时的匹配行（数字段染色）
│   ├── StickyHeaderDecoration.kt 悬浮分组头
│   └── AlphabetIndexBar.kt      右侧字母条（自绘 View）
└── util/
    ├── Pinyin.kt                中文首字母（Collator 边界法）+ 姓名 T9 码
    ├── PhoneNumbers.kt          号码归一化、后 7 位匹配键、3-4-4 分组
    └── Avatars.kt               字母头像与照片加载
```

## 两个值得记的实现点

### 1. 中文首字母：别用 ICU 转写

第一版用 `android.icu.text.Transliterator("Han-Latin")` 取拼音，真机实测**批量转写 196 个姓名花了 11.9 秒**，
首屏一直空白。改成"给 23 个拼音首字母各放一个边界汉字，用中文 Collator 比较判断落点"之后，
全部算完在 20ms 内（首次算过就缓存）。

```kotlin
// 边界表：'A' to '阿', 'B' to '八', ... 'Z' to '匝'
if (collator.compare(ch, "阿") >= 0) {
    for ((letter, boundary) in boundaries) {
        if (collator.compare(ch, boundary) >= 0) result = letter else break
    }
}
```

拼音序的组内排序也直接用 `Collator.getInstance(Locale.CHINA)`，不再自己转写全名。

### 2. 卡片是「分段圆角」而不是 CardView

原版用 `card_layout_top/middle/bottom_background` 三段 drawable 拼卡片，多个字段共用一个容器时不会断角。
这套实现简化成「一个信息组一张卡」，背景统一 `bg_card.xml`（12dp 圆角、白底、10dp 外边距），
在卡片数量多、需要合并成一张时，仍建议照原版做分段背景。

### 3. 通话记录：荣耀这套 provider 挑列

`CallLog.Calls` 的标准列不能照抄。实测 `content://call_log/calls`：

```
projection = _id:number:name:type:date:geocoded_location   ✅
projection 里带 cached_name / contact_id                    ❌ Invalid column
```

所以联系人反查是自己做的：把通讯录号码取后 7 位建索引，再用通话记录号码的后 7 位去撞，
命中就能从通话记录跳到对应联系人详情。归属地也不用离线号段库——`geocoded_location`
（如「江苏南京 联通」）系统已经给好了。

### 4. 电话页不是「一个拨号盘」，是两态

同一個页面两种状态，靠 `dialBuffer` 是否为空切换：

| 状态 | 标题 | 主体 |
|---|---|---|
| 空 | 「电话」30sp | 通话记录（未接红字 / 呼入呼出图标 / 日期） |
| 有输入 | 大号号码居中 34sp | 号码匹配列表（命中数字染蓝） |

键盘面板始终在最下方，不随状态变化。切换时只改可见性，不重建视图。

## 实测性能（本机 196 个联系人）

| 阶段 | 耗时 |
|---|---|
| Phone 表查询 | 37 ms |
| Email 表查询 | 6 ms |
| Contacts 表查询 | 35 ms |
| 拼音首字母 + 排序 | ~20 ms |
| 冷启动到列表可见 | < 1 s（`am start -W` TotalTime 约 930ms） |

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
# 本机必须显式指定 JDK 21（用户级 gradle.properties 把 java home 钉在 JDK 8）
./gradlew -Dorg.gradle.java.home=D:/Java/jdk-21 :app:assembleDebug

adb install -r app/build/outputs/apk/debug/app-debug.apk
# 首次运行需要通讯录 + 通话记录权限；调试时可直接授予
adb shell pm grant com.yuesf.contactcards android.permission.READ_CONTACTS
adb shell pm grant com.yuesf.contactcards android.permission.WRITE_CONTACTS
adb shell pm grant com.yuesf.contactcards android.permission.READ_CALL_LOG
```

## 视觉参数（从原版截图量出来的）

| 项 | 值 |
|---|---|
| 列表底色 / 详情底色 | `#FFFFFF` / `#F2F3F6` |
| 主文字 / 次要文字 | `#191919` / `#666666`（电话页）/ `#8C8C8C`（列表页） |
| 强调色（索引高亮、收藏星、匹配数字） | `#007DFF` |
| 未接来电红 / 拨号键绿 | `#D84B40` / `#5ABF60` |
| 卡片圆角 / 外边距 | 12dp / 10dp |
| 列表行高 / 头像 | 56dp / 40dp |
| 详情头像 / 姓名 | 84dp / 26sp bold |
| 卡片主标题 / 副标题 | 17sp / 12sp |
| 电话页标题 | 30sp bold，左边距 26dp |
| 通话记录行高 | 64dp，文字左边距 45dp，分隔线左缩进 46dp |
| 键盘面板 | 顶部圆角 20dp，底色 `#F2F3F6`，键位行高 72dp |
| 键位三列 | 每列 111dp，左起 16dp（右侧留白 74dp，跟原版一样左偏） |
| 数字 / 字母 | 26sp `#191919` / 9.5sp `#666666` |
| 拨号圆键 | 直径 66dp，纯色绿，白色听筒 32dp |

> 键位左偏不是 bug：原版键盘就是三列 111dp、从 16dp 起排，右侧留出 74dp 空白，
> 照着实测值还原的。
