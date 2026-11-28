# 钞能力 —— 一个简简单单的安卓记账本

Kotlin 原生开发，Material Design 风格，全部数据保存在本机（SQLite/Room），无需联网。

## 功能

- **记账**：收入/支出、金额（支持小数）、分类、日期（默认当前时间，可改）、备注；**内置数字键盘**（进页面不弹系统键盘，输完金额直接点键盘区的「保存」），默认选中第一个分类；点备注框才弹出系统文字键盘，切走页面自动收起
- **自定义分类**：新建/编辑/删除收入和支出分类，内置常用中文分类；**拖动右侧手柄即可调整分类排列优先级**（记账页网格顺序同步）；删除有账单的分类会自动「停用」而不是销毁，历史账单永远可查；停用可重新启用（重新启用后排在末尾）
- **明细**：按日分组账单列表 + 当日合计，月份切换，点账单删除
- **统计**：支持**自然月 / 自然年 / 自定义起止日期**三种时间范围（自定义区间 ≤45 天按日趋势、更长按月趋势，单日区间可用）；收入/支出/结余汇总、**支出与收入各一块分类环形图**（各自前 4 名 + 其他，柔和分类色板；中心「总支出/总收入」+ 自适应金额；外置「分类名 + 百分比」两行标签**只标注前 4 类**，中性灰指引线、左右分列自动防重叠、占比 <1% 不标注）、收支趋势折线图；**年模式额外显示全年逐月收支明细表**；记账后切回统计页自动刷新
- **导出**：一键导出全部账单为 CSV（UTF-8 带 BOM，Excel 打开中文不乱码），保存到下载目录

## 环境要求

- macOS + JDK 8~15（本项目用 Java 12 验证）
- Android SDK（compileSdk 33，缺失组件 Gradle 会自动下载，需 license 已接受）
- 模拟器或 Android 10+ 真机（minSdk 24）

## 构建

```bash
./build.sh assembleDebug
```

`build.sh` 使用独立的 `GRADLE_USER_HOME=~/.gradle-ledger`，以隔离全局
`~/.gradle/gradle.properties` 里的旧代理配置（127.0.0.1:8118 已失效）。
Gradle wrapper 的 distributionUrl 已指向腾讯镜像（github.com 直连超时）。

产物：`app/build/outputs/apk/debug/app-debug.apk`

## 安装到模拟器/手机

```bash
# 启动模拟器（本机已有 AVD：Nexus_5X_API_29）
~/Library/Android/sdk/emulator/emulator -avd Nexus_5X_API_29 -no-boot-anim -no-audio &

adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n com.liuchang.jizhang/.MainActivity
```

## 版本组合（重要，勿随意升级）

| 组件 | 版本 | 约束原因 |
|---|---|---|
| JDK | 12 | AGP 8 需要 JDK 17，本机只有 12 |
| Gradle | 7.6.4 | AGP 7.4.x 配套 |
| AGP | 7.4.2 | JDK 12 可用的最高版 |
| Kotlin | 1.8.22 | Room 2.5.2 的 kotlinx-metadata 不支持 Kotlin 1.9（kapt 会挂） |
| Room | 2.5.2 | compileSdk 33 兼容的最后一批 |
| compileSdk / targetSdk | 33 / 33 | AGP 7.4 支持上限 |
| MPAndroidChart | v3.1.0 | 经 JitPack（github 直连不通但 jitpack 可用） |

## 目录结构

```
app/src/main/java/com/liuchang/jizhang/
├── MainActivity.kt          # 单 Activity + 四 Tab（show/hide 保持状态）
├── App.kt                   # Application：数据库与仓库单例
├── data/
│   ├── db/                  # Room：Entity、DAO（统计 SQL）、建库播种
│   ├── repo/                # LedgerRepository（UI 唯一数据入口）
│   └── export/              # CSV 导出（MediaStore.Downloads + BOM）
├── ui/
│   ├── ledger/              # 明细页（按日分组）
│   ├── add/                 # 记账页（表单 + 日期选择器）
│   ├── stats/               # 统计页（饼图 + 折线图）
│   └── settings/            # 设置页 + 分类管理
└── util/                    # 金额（分存储）与日期工具
```

## 设计要点

- 金额以「分」（Long）存储，输入用 BigDecimal 解析，杜绝浮点误差
- 分类删除三层保护：UI 计数提示 → 有账单停用/无账单真删 → 外键 RESTRICT 兜底
- 分类排序：ItemTouchHelper 拖动排序，仅启用分类可拖（停用固定在底部），松手后经 Room 事务写回 sortOrder；列表查询按 `isActive DESC, sortOrder`，与记账页网格同源
- 支出/收入复用同一张环形图卡片布局（`view_stats_pie_card.xml` include 两次）；图内「前 4 名 + 暖灰其他」，图外只标前 4 类：分类名 + 彩色百分比，按切片中角分到左右两列，列内按最小行距防重叠后画中性灰指引线；中心金额用 TextView 自适应字号（超宽自动缩小）；下方配全量分类明细表
- MaterialDatePicker 返回 UTC 零点，已做本地时区换算，避免选日期差一天
