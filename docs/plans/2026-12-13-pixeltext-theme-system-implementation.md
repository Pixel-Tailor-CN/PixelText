# PixelText 主题系统实施计划

> 本计划按交付范围列出实施步骤和验收条件。用例名称是设计示例，实际验证按测试类和对应行为执行。

**目标**　用户可以在已安装列表切换主题、从照片创建主题、独立定制、恢复原版并离线交换主题包。

**架构**　Domain 表达原版、修改、有效视觉配置和个人阅读偏好。Data 以同一个库管理原子提交、图片生命周期及版本迁移。Compose 根主题和页面使用同一解析器，编辑与导入各持有隔离草稿。

**技术栈**　Kotlin、JDK 21、Compose Material 3、StateFlow、Koin、Moshi、现有 Material Color Utilities 和 ZIP 支持。

**依据**　[已确认设计](2026-12-13-pixeltext-theme-system-design.md)，尤其是第 3 至 7 节。下文源码路径以 `app/src/main/java/vip/mystery0/pixel/text/` 为根，测试根为 `app/src/test/java/vip/mystery0/pixel/text/`。

## 全局约束

- 遵守仓库 AGENTS.md，回复、文档、注释中文，日志用小写开头的英文短语，不记短信、照片 URI 或个人文字。资源覆盖英文和简体中文。保持现有架构和业务入口。
- 仅使用合成数据。主题流程无需短信权限，离线完成。选图默认只取色。主题包永远不包含个人阅读偏好、本机 ID、短信、草稿或未使用的图片。
- 本次主题系统开发包含本地 JVM 行为测试，使用 JUnit 4.13.2。同一工作树串行运行 Gradle。记录编译失败、真实行为失败和修复后的结果，区分测试桩、编译错误与可复现的运行时缺陷。
- 分开执行开发、测试审查和界面验收。每项测试核对真实行为及独立期望。拒绝空断言、自证、仅验证内部调用、过度模拟、弱化断言和测试专用生产分支。
- 每个实现任务完成后核对 `git diff --check` 和暂存清单。开发分支仅包含本任务改动。临时证据限于已忽略的目录。通过集成检查后，按[内部测试发布流程](../development/google-play-publishing.md)核对构建、版本和渠道。

## 优先审查场景

1. 作者指定背景，用户选择无图，恢复后仍能显示原图。
2. 同一位置已有不同修改，旧草稿、捏合、快速切换和删除不能互相覆盖。
3. 导入与恢复中途失败、旧库损坏或存储不足时，原库与引用图片完整。
4. 日夜共图时隐藏图、移除图和仅取色的源图不会泄漏到导出文件。
5. 同名不同内容、重复安装和异常包都不能覆盖已有定制或污染缓存。

---

### 任务 1　领域模型与旧配置迁移

文件为 `domain/theme/ThemeLibrary.kt`、`ThemeOverrides.kt`、`ThemeMigration.kt`、现有 `ThemeConfiguration.kt` 及适配器。测试为 `domain/theme/ThemeLibraryTest.kt`、`ThemeMigrationTest.kt`。仅按需在仓库根 `gradle/libs.versions.toml`、`app/build.gradle.kts` 添加 testImplementation。

- 先写 `restoreOriginalAfterExplicitNone`，作者 A 图、日间无图、暗黑 B 图，断言有效日间为空、暗黑为 B、清除日间改动后为 A、原版数据未变。另测显式继承、跨模式共图和隐藏图保留。写 `legacyReadingOnlyKeepsDefault` 与旧 v1 JSON 样例，断言仅偏好不新增主题，带背景的配置迁移为一个已启用条目，重读后不重复，未知字段局部回退。
- 运行 `./gradlew.bat :app:testDebugUnitTest --tests "*.domain.theme.*"`，记录失败原因。
- 定义有类型的 `ThemeLibrary`、`InstalledTheme`、`ThemeVisuals`、`ThemeOverrides`、`ReadingPreferences`。保留 v1 兼容读取和旧调用方。定义 `InstalledTheme.effectiveVisuals(): ThemeVisuals`、`ThemeConfiguration.toInitialLibrary(id: String, installedAt: Long): ThemeLibrary`、`ThemeLibrary.referencedAssets(): Set<ThemeImageReference>`。内置 ID 固定为 `builtin`，自建条目 ID 和时间从外部传入。日夜模式、配色、全局与列表背景、详情、字段覆盖和阅读偏好按设计第 3、4、6 节区分。不能用空值同时表示未修改和移除。
- 实现不可变切换、删除、复制、恢复原版和合并草稿规则。覆盖 `deleteActiveFallsBackToBuiltin`、`switchKeepsOverrides`、`mergePreservesConcurrentChanges`、`sameFieldConflictDoesNotOverwrite`，验证指向、修订、偏好以及全部引用集合，不能只断言操作成功。
- 用实际 Moshi 适配器验证持久化往返，覆盖显式无图、默认色和共图。再次执行上述用例和 `./gradlew.bat :app:compileDebugKotlin`，要求成功，提交领域层并列出对外接口。

### 任务 2　持久化、资源和备份

文件为 `domain/theme/ThemeLibraryRepository.kt`、`data/repository/ThemeLibraryRepositoryImpl.kt`、原配置与资源仓库、`data/backup/BackupSettingsMapper.kt`、`BackupPayloads.kt`、`BackupArchiveCodec.kt`、`data/repository/BackupRepositoryImpl.kt`、`di/AppModule.kt` 和备份文案。测试为 `data/theme/ThemeStorageTest.kt` 及 `ThemeBackupTest.kt`。

- 用临时目录和真实文件写失败用例，`failedPublishKeepsPreviousLibrary` 断言故障后重新打开仍是旧活动项且旧图可读，`removingOneOwnerKeepsFile` 验证跨主题、原版、隐藏图及使用中快照。验证首启迁移中断可重试且第二次启动不重复。
- 暴露 `ThemeLibraryRepository.library: StateFlow<ThemeLibrary>`、`suspend fun update(transform: (ThemeLibrary) -> ThemeLibrary): Result<Unit>` 和配套资源提交、快照接口。使用任务 1 模型，串行化校验与原子发布。兼容原 `ThemeConfigurationRepository` 的详情、捏合和设置读写，只保留一个权威来源。将现有编辑器按详情两图删除文件的责任移交全库回收。
- 先测 `legacyBackupPreservesOtherInstalls`、`fullBackupRestoresOriginalAndOverrides`、`invalidAssetRejectsWholeRestore`。实现备份 v1 读取、含库 v2 的全量遍历与 ID 重映射，保留原有总量、完整性及恢复保护，处理超过旧 32 个条目的合法库。无设置区不带主题库。更新中英文覆盖提示。
- 在实现前后运行 `./gradlew.bat :app:testDebugUnitTest --tests "*.data.theme.*"`，最终编译通过，复核取消与重试，提交持久化和备份。

### 任务 3　全局解析和主要页面

文件为 `ui/theme/Theme.kt`、`ConversationBackgroundColorScheme.kt`、`ConversationDetailStyle.kt`、新增 `ThemeResolver.kt`、`ConversationListStyle.kt`，现有主题预览、首页、列表系列、详情、Mock、根 Activity。测试为 `ui/theme/ThemeResolverTest.kt`。

- 先测 `forcedDarkIgnoresLightSystem`、`highContrastSuppressesCustomizations`、`detailSeedOverridesGlobalOnlyInDetail` 及背景缺失回退。以固定色系、不同日夜颜色和固定种子断言实际角色值、作用范围及图片引用。
- 定义 `resolveThemeMode(preference: ThemeModePreference, systemDark: Boolean): ThemeMode` 与 `generateMaterialColorScheme(seedColor: Int, mode: ThemeMode, fallback: ColorScheme): ColorScheme`。从已保存库或预览草稿得出相同色系，详情局部覆盖最后解析，选择器与实际默认色一致。崩溃进程不依赖 Koin。
- 按设计接入根主题、列表及其滑动层、多选、浅深色资源和系统栏。搜索、验证码、设置与其余常规页面继承全局色，个人阅读偏好与当前主题解耦。
- 在实现前后运行 `./gradlew.bat :app:testDebugUnitTest --tests "*.ui.theme.*"`，编译通过后提交。验证高对比度与恢复、列表滑动和长文字。

### 任务 4　主题库界面、创建与编辑

`viewmodel/ThemeLibraryViewModel.kt`、`ThemeEditorViewModel.kt`、`ui/screen/theme/ThemeLibraryScreen.kt`、`ThemeEditorScreen.kt` 与预览组件负责主题库和编辑器。旧详情路由转到当前主题的详情分区。入口和依赖由 `ui/AppNavigation.kt`、`ui/ThemeRoutes.kt`、`ui/screen/SettingsScreen.kt` 和 Koin 接入。核心测试包括 `ThemeLibrarySessionTest`、`ThemeEditSessionTest`、`ThemeUiHelpersTest` 和 `ThemeNavigationTest`。

- 先测 `editInactiveDoesNotActivate`、`cancelPickDoesNotInstall`、`lateImageDoesNotRetarget`、`failedSaveKeepsDraft`、`readingOnlyDoesNotCloneBuiltin`。用可控的选择结果和保存失败驱动真实状态变更，断言目标 ID、预览、库和草稿，拒绝依赖时间等待。
- 按交互设计实现 `ThemeLibraryScreen` 与 `ThemeEditorScreen`，共享 `StateFlow` 预览草稿，按安装 ID 与起始修订保存。切换、查看原版、恢复、重命名、复制、删除与退出保护按设计第 3 节执行。
- 接入图片、颜色、已有主题三种创建方式。仅取色不持久化图片，预览只用合成数据。实现列表、详情和共用阅读选项，保留现有详情功能。接入路由与双语文案。
- 运行 `./gradlew.bat :app:testDebugUnitTest --tests "*.viewmodel.theme.*"` 和调试构建，检查三套连续切换、旋转、暗黑、冲突及取消。在实机或模拟器上验收实际渲染效果。

### 任务 5　离线主题文件

新增 `domain/theme/ThemePackage.kt`、`data/theme/ThemePackageCodec.kt`、`ThemePackageRepository.kt`、`viewmodel/ThemeImportViewModel.kt`、`ui/screen/theme/ThemeImportScreen.kt`、专用分享 Provider 和路径 XML。修改清单、导航、主题菜单、双语文案与注入。测试为 `data/theme/ThemePackageTest.kt`。

- 先测 `originalAndPersonalPackagesContainDifferentAssets`，分别解包断言完整文件集合、配置字段、图片内容和私有字段缺席，覆盖日夜共图、仅取色、仅一侧替换及隐藏原图。测试重打包识别、同名不同内容、重复安装不覆盖。
- 从 `InstalledTheme` 生成公开配置，按选定版本解析实际使用的日夜图片。实现 `ThemePackageCodec.write` 和 `ThemePackageCodec.inspect`，使用设计第 5 节的 ZIP 格式、版本、字段和上限。先验证再预览，安装重映射 ID，失败清理暂存。
- 使用真实短小 ZIP 样例测试非法路径、重复键、缺图、多余资源、摘要错误、超限、截断、未知版本和取消。断言未新增条目、旧定制可用、无残留文件。以边界值区分合法与超限，禁止只测试文件后缀。
- 实现导出、分享、应用内选取、专用 MIME 外部打开及预览安装。不要扩大通用分享过滤器或暴露私有目录。执行 `./gradlew.bat :app:testDebugUnitTest --tests "*.data.theme.ThemePackageTest"`、编译与清单审查并提交。

### 任务 6　交付验证

- 对照全部差异审查设置、主题及系统入口，核查每一项测试代码和原始结果。逐例给出审查结论和理由。拒绝项交回编码者重写并复审。
- 以 JDK 21 串行运行 `./gradlew.bat :app:testDebugUnitTest :app:lintDebug :app:assembleDebug`，检查测试 XML、Lint 报告和 APK。明确记录失败和未验证项。
- 在真实渲染的页面上检查窄屏、宽屏、浅深、动态色、高对比度、大字体、长文本、加载、错误、禁用、空态、预览与安装效果。逐条复验整改。双设备验证交换及既有短信入口，缺少真机时单列未验行为。
- 根据最终行为更新 README.md、PRIVACY.md 和设计状态，审查最终分支与文件清单。所有正式内容均不得引用临时证据。
