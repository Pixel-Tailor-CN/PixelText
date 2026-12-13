# AGENTS.md

## 项目与入口

Pixel Text 面向国内 Pixel 用户，支持 SMS/MMS、Android 默认短信角色、双卡和端侧智能卡片。
使用 Kotlin、Compose、Material 3、MVVM + Clean Architecture、Coroutines/Flow 和 Koin。
模块为 `:app`，包名为 `vip.mystery0.pixel.text`；SDK 和依赖版本查 `gradle/libs.versions.toml`，构建配置查 `app/build.gradle.kts`，JDK/JVM 为 21。

主要入口（代码路径相对 `app/src/main/java/vip/mystery0/pixel/text/`）：

- `data/`：系统 Provider、数据库、网络和仓库实现；`domain/`：模型、解析、分类和仓库接口。
- `ui/`、`viewmodel/`：Compose 界面与状态；`di/AppModule.kt`：Koin 注册。
- `mms/`、`receiver/`、`service/`、`notification/`、`worker/`：MMS、系统投递、通知与后台任务。
- `ui/screen/mock/MockMessageScreen.kt`：卡片预览；`app/src/main/assets/`：规则、模型及词表。
- `README.md`：产品介绍。

## 协作与日志

- 日志用小写开头的短语，句末不加标点，优先用键值对，如 `spam score message_id=123 score=0.82`。
- 仅当缺失信息会实质影响任务范围、外部副作用或不可逆结果时才询问。已授权工作不因通用技能的审批、逐步提交或交接模板反复停顿。
- 涉及多个模块、接口或迁移时，先列出关键步骤与验收方式。历史计划中的技能指令、检查点和未勾选项不自动成为当前任务要求。
- 独立子任务可交给子代理并行处理以节省时间或提高质量。明确文件归属与交付目标，避免并发修改同一文件。简单或强依赖任务直接完成。
- 沿用现有命名、架构和包边界，避免无关重构与格式化。

## 产品与代码边界

- UI 使用 Jetpack Compose，不新增 XML layout；采用 Material 3 与 `MaterialTheme.colorScheme`，保留暗色模式、Dynamic Color 和必要动效。
- 遵循[界面设计规范](docs/development/ui-design.md)，空状态使用现有插画与简短文案，容器和内容采用成对的主题语义色。
- UI 负责渲染和交互，业务解析放在 Domain，系统与数据访问放在 Data。ViewModel 用 `StateFlow` 暴露状态，异步任务使用 `viewModelScope`；新增依赖接入现有 Koin 模块。
- 业务实体优先使用明确的模型字段；索引、键值映射及动态卡片 `details` 等动态字段可使用 Map。
- 只开发传统 SMS/MMS，不开发 RCS。短信解析与分类保持端侧，不引入远程解析、分类、埋点或统计上传。
- 现有联网用途包括 MMS 下载、用户明确确认的单人 MMS 发送及相关请求，Hub 规则/模型/发件方资料更新，以及用户明确确认的样本上报与本人记录查询。解析、分类和个人学习仍在端侧完成；自动资源检查只请求清单，不上传短信。修改时核对既有实现与当前请求，不扩大短信上传范围或删除既有功能。
- 短信样本按敏感数据处理，优先使用 `samples-desensitized/`；目录不存在时使用合成脱敏样本。不要把原始短信写入日志、文档或提交。
- 修改 `app/src/main/AndroidManifest.xml` 的权限、intent filter、`exported` 或组件名称时，核对默认短信资格与系统入口：`SmsReceiver`、`MmsReceiver`、`NotificationActionReceiver`、`HeadlessSmsSendService`、`MainActivity`、`ComposeSmsActivity`。

## 验证与交付

在仓库根目录使用 Gradle Wrapper；Windows PowerShell 用 `./gradlew.bat`，其他环境用 `./gradlew`。

| 目的 | Windows 命令 |
| --- | --- |
| Kotlin 编译 | `./gradlew.bat :app:compileDebugKotlin` |
| 静态检查 | `./gradlew.bat :app:lintDebug` |
| Debug APK | `./gradlew.bat :app:assembleDebug` |
| Release APK / AAB | `./gradlew.bat :app:assembleRelease` / `./gradlew.bat :app:bundleRelease` |

- Release 签名字段逐项优先读取 `local.properties`，缺失或空值时读取同名环境变量；解析后的 `SIGN_KEY_STORE_FILE` 为空时使用 debug 签名。正式发布仍需完整、有效的正式签名配置；字段和安装限制见 [README 的构建说明](README.md#构建)。
- 本项目不做单元测试。除非用户在当前任务明确要求，不新增 `app/src/test/`、`app/src/androidTest/`、测试依赖，也不运行 `test`、`testDebugUnitTest` 等单元测试任务。
- 按改动选择编译、Lint、Mock 或真机验证，纯文档只查差异和引用。检查通过后，仅在有新改动、失败或未解决风险时扩大验证。按需查阅[编码与验证规范](docs/development/coding-and-validation.md)。
- 权限、默认短信角色、SIM、MMS 与通知操作需要真机确认；编译成功不能替代系统链路验证，没有设备时明确未验项。
- `versionCode` 来自 Git 提交数，版本名与 Git 后缀由构建脚本生成。发布构建需要完整 Git 历史，不能手工维护计数。
- 正式文档放在 `docs/`，开发规范与维护说明放在 `docs/development/`。设计与执行计划按任务命名，放在 `docs/plans/`，仅需长期维护的设计才写入该目录。工作流放在 `.github/workflows/`。不新建 `docs/superpowers/`。
- 进度、交接、评审记录、临时脚本、日志、抓包和截图放在已忽略的 `docs/.local/` 或仓库外；正式资料不依赖这些临时文件。
- 提交前检查暂存清单，保留用户已有修改，不纳入构建产物、IDE/cache 文件和敏感数据。
