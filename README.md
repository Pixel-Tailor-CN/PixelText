# Pixel Text

Pixel Text 是一款面向国内 Pixel 用户的 Android SMS/MMS 应用，目标是在保持原生 Android 审美和隐私优先的前提下，补足
Pixel 系列在国内默认短信体验上的本地化短板。

应用支持作为系统默认短信应用运行，接管基础短信和彩信收发，并通过本地规则与端侧模型把验证码、票务、银行动账、快递等服务短信转化为
Material You 卡片。

## 核心特性

- **默认短信应用支持**：声明并实现 SMS/MMS 投递接收、快速回复、外部发送入口和通知操作所需的 Android 组件。
- **短信和彩信收发**：支持短信读取、发送、会话详情展示，以及 MMS 接收、下载、解析、附件展示和单人发送。
- **本地智能卡片**：基于内置 `rules.json` 在本地解析验证码、12306/汇联易票务、银行动账、快递通知等短信。
- **验证码快捷体验**：验证码卡片支持一键复制，通知中可显示验证码复制操作。
- **骚扰短信识别**：使用 TensorFlow Lite 模型在设备上识别完整短信正文，支持新短信识别、历史短信扫描、骚扰会话列表和相关提醒设置。
- **会话管理**：支持会话列表本地缓存、下拉刷新、搜索筛选、归档、删除、标记已读和全部已读。
- **消息操作**：会话详情支持多选、删除、复制、分享、转发、让 AI 学习正常/骚扰标签，以及原文双指缩放。
- **我的上报**：按月查看本人上报记录与审核详情；支持从列表或短信详情进入脱敏表单，人工确认后提交，结果不确定时可恢复并复用原请求重试。记录与本次安装关联，卸载或清除数据后将无法访问。
- **双卡双待**：识别 SIM 卡信息，在会话中显示卡名，并支持发送/回复时选择 SIM。
- **Material You**　使用 Jetpack Compose 与 Material 3，支持动态取色、暗色模式和原生 Compose 交互。
- **主题库**　支持从照片或颜色生成日间和暗黑配色，独立调整会话列表和详情，点击卡片即可切换已安装主题。
- **名称与图标切换**：首次安装及未保存自定义选择的旧版升级默认使用「Pixel Text」与经典蓝色图标；已保存的选择继续保留。可在设置的「显示与外观」中独立选择名称和图标，预览后应用；支持系统主题图标。名称同步至桌面与应用主界面，系统通知顶部保持「Pixel Text」。

## 创建和分享主题

打开「设置 → 显示与外观 → 主题」，点「创建 → 从图片创建」。选一张照片，预览日间和暗黑效果，为主题命名后点「保存并应用」。默认只提取颜色。想在会话列表和详情中显示这张照片时，再开启「同时用作背景」。

- **切换与编辑**　点主题卡片即可切换。可以单独修改列表、聊天气泡和输入区，也可以查看或恢复作者原版。消息字号、SIM 信息显示方式和输入提示由所有主题共用。
- **分享一套主题**　从卡片菜单导出或分享 `.pttheme` 文件。有个人修改时可以选择原版或我的版本。请核对将要分享的背景图，接收方可以保存这些图片。
- **安装收到的主题**　从主题库导入文件，预览后选择「安装」或「安装并应用」。重复导入时可切换到已有版本，保留自己的修改。
- **迁移全部主题**　在「备份与恢复」里勾选「设置与主题」。新版备份会包含所有主题和保留的背景图，恢复时会替换本机主题库。详见[备份格式与恢复行为](docs/development/backup-format.md)。

## 彩信发送

支持向一个明确电话号码发送彩信，可添加正文、主题和附件，并选择发送 SIM。静态图片可在本地适配；音视频与文件按运营商大小限制发送原件。

系统接管后无法撤回；发送结果未知时不会自动重发，手动另发前会提示重复送达和费用风险。

## 个人学习与样本贡献

个人学习默认关闭，可在短信详情通过“让 AI 学习”标记正常或骚扰短信，帮助本机调整识别结果。学习在设备上完成，图片和附件不参与学习。

在“设置 → 骚扰识别与拦截 → 个人学习”中可查看状态、管理样本。关闭功能会保留学习数据；删除原短信不会删除对应的学习样本，需在此单独删除或清空。学习数据不参与备份和设备迁移，卸载或清除应用数据后会丢失。

样本贡献是独立的可选操作。你可以只在本机学习，也可编辑贡献草稿并使用“辅助脱敏”；检查内容、勾选确认并点击上报后才会上传。草稿编辑和上报结果不影响本地学习数据。

## 隐私与网络

持续使用一段时间后，首页可能显示一次「支持与评价」临时卡片，可前往 Google Play 评价或进入赞助页；关闭或点击任一入口后不再自动提示，未操作时最多显示 7 天。使用门槛仅在本机判断，不统计短信内容，也不上传使用记录。两个入口始终保留在「设置 → 关于与帮助」。

「设置 → 关于 → 支持开发者」提供自愿赞助入口，不解锁任何功能或权益。进入页面时从官网获取赞助配置与收款码，可保存图片到相册并打开支付宝或微信；支付应用内的操作由你继续确认，本应用不记录支付状态。官网配置异常或网络不可用时可重试或访问官网，不影响短信功能。

短信解析、智能卡片生成、骚扰短信识别和个人学习都在本地完成，设置数据保存在本机。只有你主动确认上报时，才会将确认后的脱敏样本及确认页展示的必要身份、版本和可选学习反馈字段发送到 PixelText Hub；不会自动上传短信内容进行解析或分类。

应用包含 `INTERNET` 权限，用于 MMS 等必要请求、规则/模型/发件方资料更新、你主动上报和查看本人记录，以及主动打开赞助页时获取官网配置与收款码；短信内容解析、分类和统计不依赖网络服务。学习样本、个人参数、安装身份、待确认请求与显式保留草稿不参与备份，详见 [隐私政策](PRIVACY.md)。

## 技术栈

- **语言**：Kotlin
- **UI**：Jetpack Compose、Material 3、Navigation Compose
- **架构**：MVVM + Clean Architecture
- **异步**：Coroutines、Flow、WorkManager
- **依赖注入**：Koin
- **本地存储**：Room、SharedPreferences
- **系统数据源**：Android Telephony Provider、ContentResolver
- **端侧模型**：TensorFlow Lite

## 项目信息

- **包名 / namespace**：`vip.mystery0.pixel.text`
- **最低系统版本**：Android 12（API 31）
- **目标 / 编译 SDK**：由 `gradle/libs.versions.toml` 管理
- **版本号**：由 `gradle/libs.versions.toml` 与 Git 提交信息生成

## 主要目录

```text
app/src/main/java/vip/mystery0/pixel/text/
├── data/          # Room 数据库、Repository 实现、系统数据源
├── domain/        # 领域模型、解析器、仓库接口、骚扰识别接口
├── di/            # Koin 依赖注入
├── mms/           # MMS 接收、下载、发送及 PDU 处理
├── notification/  # 短信通知与历史识别通知
├── receiver/      # SMS/MMS/通知操作 Receiver
├── service/       # 默认短信应用快速回复 Service
├── smartspacer/   # Smartspacer 插件目标与数据源集成
├── ui/            # Compose UI、卡片、搜索、设置、会话页面
├── util/          # 工具类
├── viewmodel/     # 页面状态与交互 ViewModel
└── worker/        # 消息同步、骚扰识别、个人学习及其他后台任务
```

## 构建

在仓库根目录使用 Gradle Wrapper，JDK/JVM 为 21。下例使用 `./gradlew`；Windows PowerShell 对应使用 `./gradlew.bat`：

```bash
./gradlew assembleDebug
```

常用检查：

```bash
./gradlew :app:compileDebugKotlin
./gradlew :app:lintDebug
```

Release APK / AAB 构建：

```bash
./gradlew assembleRelease
./gradlew bundleRelease
```

### 签名配置

签名由 [`signing.gradle`](signing.gradle) 读取，支持以下字段：

| 字段 | 含义 |
| --- | --- |
| `SIGN_KEY_STORE_FILE` | keystore 文件路径 |
| `SIGN_KEY_STORE_PASSWORD` | keystore 密码 |
| `SIGN_KEY_ALIAS` | 签名密钥别名 |
| `SIGN_KEY_PASSWORD` | 签名密钥密码 |

每个字段优先读取仓库根目录的 `local.properties`，未配置或值为空时再读取同名环境变量。
因此，只有 `sdk.dir` 的 `local.properties` 也可以与环境变量中的签名配置同时使用；本地同步和构建无需提供正式签名材料。

解析后的 `SIGN_KEY_STORE_FILE` 为空时，Release 构建会回退到本机的 debug 签名，便于本地验证。
配置了 keystore 路径时，应同时提供其余三个有效字段；此时不会因其他字段缺失而自动回退。
正式发布必须使用完整、有效的正式签名配置，当前[发布工作流](.github/workflows/release.yml)通过环境变量注入。

另有独立的 [Google Play 内部测试工作流](.github/workflows/google-play-internal.yml)：仅当 `main` 主分支推送的最后一个提交信息包含 `ci`（不区分大小写）时，构建 Release AAB 并上传内部测试，此流程不创建 GitHub Release。原有 `v*` 标签 Release 流程保持不变。API、服务账号与 Secret 配置见 [Google Play 自动发布说明](docs/development/google-play-publishing.md)。

使用 debug 签名的 Release 包仍保留混淆、资源压缩和正式包名 `vip.mystery0.pixel.text`，无法直接覆盖安装到正式签名版本上。
日常调试可使用包名带 `.debug` 后缀的 Debug 构建；签名不同的本地 Release 构建可在独立测试设备或模拟器中验证。

## 第三方来源与许可

MMS 解析器的 AOSP 来源、本地修改及相关依赖的许可声明见 [第三方来源与许可](docs/licenses/README.md)。

## 开发者

Pixel Text 属于 **Mystery00** 的 Pixel 工具矩阵成员。
