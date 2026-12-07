# 联系人卡片（contact-cards）

照着荣耀自带联系人 App 的界面和交互，重写的一套独立实现。
不是反编译产物，是从零写的 Kotlin + 原生 View 工程，可直接编译安装。

- 包名：`com.yuesf.contactcards`　应用名：联系人卡片
- 技术栈：Kotlin 2.0.21 / AGP 8.7.3 / minSdk 26 / targetSdk 34 / View 体系（无 Compose）
- 产物：`contact-cards.apk`（5.7 MB，debug 签名，装在真机上跑过）

## 截图

| 列表 | 搜索 | 详情 | 收藏 |
|---|---|---|---|
| ![](screenshots/01-联系人列表.png) | ![](screenshots/02-搜索.png) | ![](screenshots/03-详情卡片.png) | ![](screenshots/04-收藏.png) |

## 已实现的功能

- **联系人列表**：读取系统通讯录，按拼音首字母分组，A–Z 索引条可拖动跳转，分组标题悬浮
- **搜索**：按姓名、首字母、号码实时过滤，搜索时隐藏「群组 / 我的名片」入口
- **详情页**：大头像 + 姓名 + 分段圆角卡片（号码卡带「拨打 / 短信」两个动作，铃声卡占位）
- **收藏**：详情页可切换收藏状态，写回系统通讯录；收藏页同步展示
- **拨号 tab**：3×4 键盘 + 号码显示 + 跳系统拨号盘
- **编辑 / 更多**：调起系统联系人编辑器、分享联系人文本
- **头像**：有照片直接加载（圆形裁剪），没有照片用姓名首字 + 名字哈希取色

## 未实现（和原版的差距）

| 原版能力 | 状态 |
|---|---|
| 群组、我的名片 | 只有入口，点了弹提示 |
| 号码归属地（「安徽安庆 移动」） | 只显示号码类型（手机/工作…），归属地需要离线号段库 |
| 拼音全拼搜索（输入 `anba` 找安爸） | 只支持首字母与姓名子串；全拼需要拼音词库 |
| 名片扫描、RCS 状态、车机版、桌面卡片 | 未做（原件里是 200+ 类的独立模块） |
| 沉浸式状态栏、毛玻璃动效 | 未做 |

## 目录结构

```
app/src/main/java/com/yuesf/contactcards/
├── MainActivity.kt              三 tab 容器 + 列表 + 搜索 + 拨号盘
├── ContactDetailActivity.kt     详情页，按 mimetype 拼卡片
├── data/
│   ├── Contact.kt               联系人模型（首字母、展示号码、匹配规则）
│   └── ContactRepository.kt     Contacts + Phone + Email 三表读取与排序
├── ui/
│   ├── ContactAdapter.kt        列表适配器（特殊行 / 分组头 / 联系人行）
│   ├── StickyHeaderDecoration.kt 悬浮分组头
│   └── AlphabetIndexBar.kt      右侧字母条（自绘 View）
└── util/
    ├── Pinyin.kt                中文首字母（Collator 边界法）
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
# 首次运行需要通讯录权限；调试时可直接授予
adb shell pm grant com.yuesf.contactcards android.permission.READ_CONTACTS
adb shell pm grant com.yuesf.contactcards android.permission.WRITE_CONTACTS
```

## 视觉参数（从原版截图量出来的）

| 项 | 值 |
|---|---|
| 列表底色 / 详情底色 | `#FFFFFF` / `#F2F3F6` |
| 主文字 / 次要文字 | `#191919` / `#8C8C8C` |
| 强调色（索引高亮、收藏星） | `#007DFF` |
| 卡片圆角 / 外边距 | 12dp / 10dp |
| 列表行高 / 头像 | 56dp / 40dp |
| 详情头像 / 姓名 | 84dp / 26sp bold |
| 卡片主标题 / 副标题 | 17sp / 12sp |
