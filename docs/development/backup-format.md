# 应用数据备份与恢复

实现入口：设置 → 备份与维护 → 备份与恢复。当前仅支持 SMS，不包含 MMS/附件、RCS、第三方备份格式、定时备份或应用主动上传。

## 数据流与恢复语义

备份前复用 `MessageMirrorSynchronizer.withSmsBackupSnapshot` 完成新一轮 SMS 对账并处理 SMS 脏记录；同步和快照共用镜像锁，不等待 MMS 附件。应用库通过一致读事务复制允许数据到干净的新库，包含 WAL 中已提交数据，不复制系统短信数据库、不另写 Provider 导出扫描器。

恢复在私有隔离目录中校验全部文件，从快照逐条读取 SMS，经字段白名单写入目标 Provider，然后重新对账当前镜像及重建索引。备份库不替换运行库，也不注册给当前同步器。设置、Room 与 Provider 不构成整体事务；执行中断会保留已写入数据。

同一时间只有一个操作。任务由应用作用域管理，离开页面不自动取消；需保持应用前台，不保证后台连续执行或进程死亡自动续传。重新导入会重新读取目标 Provider 并去重。

## 容器版本与兼容性

`.ptbackup` 使用 ZIP 容器。新导出包含「设置与主题」时使用版本 2，仅导出规则或短信时沿用版本 1。恢复支持这两个版本。备份只允许以下条目，实际内容取决于用户的选择。

```text
manifest.json
settings.json
databases/message_mirror.db
databases/spam.db
databases/conversation_archive.db
theme/<assetId>.webp
```

未选类别不包含对应数据。`spam.db` 既可承载规则，也可承载 SMS 放行状态；不能因文件存在就恢复整库。选中 SMS 时生成三个快照库（即使为空），仅规则时只有 spam.db，仅设置时没有数据库。

这些文件是固定的备份传输格式。运行时的骚扰规则、验证码和归档状态已合入 `message_mirror.db` v7；导出仍生成上述文件，不会在应用数据目录重新创建三个旧业务库。验证码索引不导出，恢复后重新识别。

`manifest.json`：

| 字段 | 说明 |
| --- | --- |
| format / schemaVersion | `pixeltext-backup` / `1` 或 `2` |
| appVersion / createdAt | 来源应用版本、快照生成时间（毫秒） |
| smsSyncedAt | 本次 SMS 同步完成时间；不含 SMS 时省略 |
| sections | `SETTINGS`、`RULES`、`SMS` 的非空、无重复列表 |
| smsCount | 快照 SMS 数量 |
| mirrorVersion / spamVersion / archiveVersion | 两个容器版本均使用 `3` / `3` / `1` |
| entries | 每个有效载荷的 name、size（字节）、sha256；不包含 manifest 自身 |

容器、设置载荷和数据库分别校验版本。含设置时，`settings.json` 的 `version` 必须与清单的 `schemaVersion` 一致。旧设置未写 `version` 时按版本 1 读取。主题库自身的版本单独验证。引入新的数据库版本时，需要提供隔离读取适配或迁移与兼容验证，禁止在恢复过程中销毁旧数据。

### 数据库白名单

| 文件 | 允许业务表 | 输出数据 |
| --- | --- | --- |
| message_mirror.db | mirror_message、mirror_sms | 仅 transport=SMS 的协议父子字段，不含运行时分类字段 |
| spam.db | blocked_keyword、sender_whitelist_rule、spam_allowed_message | 所选规则，以及选中 SMS 对应的单条放行 |
| conversation_archive.db | archived_conversation | 能关联到快照 SMS 的归档标记 |

保留协议规定的表结构、user_version 和必要的 SQLite 自动索引/序列；Android 的标准 `android_metadata(locale TEXT)` 可以存在。允许两个确定结构的可选索引 `backup_sms_source`（sourceId 唯一索引）、`backup_sms_thread`（threadId 索引），用于避免状态关联扫描退化。无索引的同版本快照仍可读取，但 sourceId 不允许重复。

不包含 MMS 数据、附件、个人学习数据/模型/设置、云端发件方资源包、彩信发送草稿及请求、同步进度、脏记录、下载/清理队列、分类分数或镜像派生缓存。恢复即时重建关键词和验证码索引；模型历史分数不迁移，全量模型识别仍沿用设置页的既有入口。归档快照的 snippet、display_name、计数和 MMS 标记清空，防止混合会话彩信摘要被夹带；恢复时按目标会话重算。快照从新库生成，不能在整库副本上仅 DELETE 后打包。暂存库采用 DELETE journal 模式，关闭后只打包主文件，不包含 journal/WAL/SHM。

归档运行表仅存 `thread_id`、`archived_at`。导出补齐旧协议的展示字段为空值或零，恢复只读取归档关系和归档时间，页面摘要关联当前短信生成。

原 `localId` 是包内 backupId；sourceId/threadId 用于本包关联，不直接写入目标。单条放行先核对源消息指纹，再刷新并取得目标镜像身份，按目标 localId/revision 条件写入 RELEASED 放行；不在运行库重建旧 `spam_allowed_message` 指纹表。导出从同一运行库为三个输出文件分别建立读事务，不承诺跨输出文件的全局快照。SMS 及其放行来源在同一读事务内捕获；旧协议 `allowed_at` 使用导出时间，运行消息行没有原始放行操作时间。无法可靠关联时计入跳过数量。

### SMS 写回

使用地址、正文、毫秒日期、规范化箱类型的确定性 SHA-256 作为查找索引，并精确核对目标字段。null 与空字符串区分；号码不做有损归一化。匹配是一对一的多重集合匹配，保留同键真实重复数量，仅补足目标缺少的条数。目标索引和 ID 映射落盘，不将全部短信常驻内存。

- 既有匹配短信不覆盖 read/seen。
- 新消息保留正文、地址、日期、已读/已见、date_sent、locked、reply_path_present、status、subject、service_center 等允许字段。
- outbox/queued（4/6）恢复为 failed（5），不启动发送；去重同样采用该规范化类型。
- 不写旧 `_id/thread_id/sub_id` 或 creator；sub_id 使用未知值 -1，Provider 生成目标 ID/threadId。
- 草稿可保留空地址；目标 Provider 拒绝某记录时停止后续写入并报告部分结果。
- 原始 rawSnapshot 仅随镜像保留，不把所有原始列直接转换成 ContentValues。

其他应用并发改写目标 Provider 时不承诺全局 exactly-once；不同设备若改写号码或时间，保守匹配可能产生重复，但不为去重而删除现有短信。

## 可迁移设置

`settings.json` 包含 `preferences` 列表、主题数据及 Smartspacer 默认三项筛选。每项偏好由 `key`、`type` 和字符串编码的 `value` 组成。`type` 仅允许 `boolean`、`int`、`long`、`string`。恢复时校验白名单、类型、范围、枚举和通知文案。`BackupPreferenceSpecs.kt` 的 `PORTABLE_PREFERENCE_SHAPES` 维护可迁移的应用偏好。

- 自动下载彩信偏好（不代表备份彩信内容）；骚扰检测、不提醒、自动操作、隔离及全文显示。
- 智能卡片、验证码快捷复制、锁屏隐藏、原文显示、自动删除及保留天数。
- 未读标记、时间显示、左右滑动操作、通知按钮文案/顺序、短信通知图标。
- 资源自动检查开关及周期。
- 服务信息折叠开关 `service_messages_fold_enabled` 和收起到菜单状态 `service_messages_collapsed_to_menu` 均为可选布尔键。旧备份缺少任一键时该键恢复为 `false`，不升级备份格式版本。

- 已安装的主题、当前选择、应用外观模式、阅读偏好及主题库引用的全部背景图。
- Smartspacer 默认普通/骚扰/归档筛选；不复制旧组件实例 ID。

手动归属覆写表 `service_message_override`、推荐记录 `service_message_prompt` 和发件方资料包不随设置备份迁移。恢复后若已开启折叠但没有本地资料，仍按号码形态分类，可在服务信息页补下载资料。

不迁移资源版本、更新时间、检查时间、权限、默认短信资格、系统通知渠道、调试开关和教学提示。主题库、应用偏好和默认筛选分阶段提交。某一阶段失败时，已完成的阶段仍然生效。

### 恢复主题

| 设置载荷 | 勾选「设置与主题」后确认恢复的结果 |
| --- | --- |
| 版本 1，`theme` 有视觉定制 | 将旧详情配置迁移为一套主题并启用，恢复阅读偏好，保留本机其他主题和图片。 |
| 版本 1，`theme` 只有阅读偏好或默认外观 | 恢复阅读偏好并启用内置默认主题，保留本机其他主题和图片。 |
| 版本 2，`themeLibrary` | 用备份中的完整主题库替换本机主题库，同时还原当前主题、外观模式和阅读偏好。本机未备份的修改和背景图可能丢失。 |

预览时，应用会检查包中所有分区。恢复时取消勾选「设置与主题」会跳过主题库和偏好的写入。导出时未选择这个分区，应用不会读取主题库，包内也不能带有 `settings.json` 或 `theme/` 图片。

版本 2 按主题库快照收集所有安装项的原版、个人修改及背景图，包括被个人设置遮住的原图和日夜共图时保留的另一张图。多处引用同一个图片 ID 时只打包一次。备份可能包含平时看不到的私人图片，保存前请确认文件位置和加密选项。

恢复前会复核暂存数据的长度和 SHA-256，核对图片条目与引用集合。缺图、额外图片、损坏字段、未知版本及新旧载荷混用都会阻止恢复。应用为新增图片和非内置安装项分配新的本机 ID，更新所有引用和当前选择。先准备图片，再原子替换索引。提交失败时保留旧索引并回收本次未采用的图片。仍有安装项、编辑会话或导出快照持有的图片继续保留。

## 加密、验证与限额

当前版本目录使用 `net.lingala.zip4j:zip4j:2.11.6`，全部有效载荷连同 manifest 采用 ZIP AES-256 认证加密；不使用 ZipCrypto，不自行设计密码学协议。未加密包结构相同。ZIP 条目名称和大小等元信息可能可见；未加密包的 SHA-256 只检测损坏，不认证来源。

密码仅保存在当前操作内存，不写 SharedPreferences、日志、WorkManager Data 或 SavedStateHandle，完成后清理可变字符数组；密码输入不使用 rememberSaveable。密码丢失不可找回。

解密必须完整读取条目并验证认证码、哈希、长度、清单与实际文件集合，再以只读方式检查数据库版本/结构/完整性/外键及全部记录语义；拒绝意外表、视图、触发器、虚拟表、路径穿越、重复条目及运行态数据。不执行备份内提供的任意 SQL。所有验证通过后才展示可恢复预览，使用 token 引用私有快照，不重新读取可能已被替换的外部 URI。

| 限额 | 版本 1 | 版本 2 |
| --- | --- | --- |
| ZIP 条目数（含清单） | 32 | 1,024 |
| `manifest.json` | 4 MiB | 4 MiB |
| `settings.json` | 4 MiB | 16 MiB |
| 输入归档、输出归档、解压总量 | 各 4 GiB | 各 4 GiB |
| 单张背景图 | 32 MiB，宽高各不超过 8,192 像素 | 同左 |

两个版本均限制短信数量最多 100 万条，单条文本及 rawSnapshot 负载最多 1 MiB。关键词最多 10 万条，原词和归一化词负载预算 4 MiB。白名单合并后最多 500 条。超限时操作失败。

临时文件放 `noBackupFilesDir/backup-staging`，完成/取消删除，应用导航初始化备份仓库时异步清理上次遗留数据。不会进入 Android 自动备份；不承诺闪存安全擦除。SAF 输出失败尽力删除新建文件，用户仍应检查不完整目标文件。

## Android 系统备份边界

手动 `.ptbackup` 与 Android 系统备份是独立通道。`app/src/main/res/xml/data_extraction_rules.xml` 的云备份与设备迁移均显式排除 `message_mirror.db` 及 WAL/SHM、`outgoing_mms.db` 及 WAL/SHM、`mms-send-pdu/`、`mms-download/` 和 `mms_download_requests.xml`；个人学习数据库及 journal/WAL/SHM、`personal_learning_settings.xml`、`personal-learning/` 也被排除。兼容配置 `backup_rules.xml` 保留同类排除；两者还有 root 域排除，不能据此把其他独立域的所有文件都宣称为已排除。备份暂存和保护库位于 `noBackupFilesDir`，不进入系统自动备份。

## 恢复保护与错误

`RestoreSafetyCoordinator` 在 `backup_operation` 偏好中持久化保护 active 标记、计数摘要和已完成类别（不保存可逐阶段断点续传的执行位置）；恢复启动与验证码清理的每个删除批次共用删除锁。历史消息写入前先在 `noBackupFilesDir/backup-protected.db` 持久化内容身份摘要，再调用 Provider，覆盖插入后记账前进程死亡的窗口。

收信 worker 在保护锁内判断当前消息是否为本次恢复的历史身份；历史消息不重放通知或自动操作。保护期间真实新收信仍可分类和通知，仅暂停其自动垃圾短信操作。锁顺序为恢复保护锁 → 白名单决策锁，保存分类结果时不得在已持有的白名单锁内再次调用会获取该锁的仓库。

恢复完成、失败或取消后，用户确认结果才能解除保护。进程重启后可重新选择文件去重恢复，也可保留部分数据并结束保护。重新导入会重新计数。中断摘要以最后持久化的进度为准，Provider 写入与应用进度无法作为同一个事务提交。结果列出已完成的类别，涉及短信时还会显示新增、已存在、失败、未处理、出站转失败及关联跳过的数量。

解除保护前提示后续常规验证码清理可能删除过期历史验证码，可选择关闭自动删除；不是永久豁免历史消息。权限/角色每条写入前复核；仅设置和规则操作不要求默认短信资格。

## 验证边界

版本 2 的主题备份使用 JVM 临时目录和真实 ZIP 验证新旧设置解析、图片与 ID 重映射、限额、取消、损坏拒绝及提交失败回滚。另在 API 37 模拟器中使用合成数据和系统文件选择器，验证了加密与明文、错误密码、无默认短信资格下的规则与设置恢复、旧版阅读偏好、含背景图的旧版升级与新版往返、坏图及缺图拦截。

模拟器不替代 API 31、不同厂商 Provider、真实双卡和运营商环境；磁盘耗尽、权限撤回、百万条极限及全部并发删除窗口也需要独立验证。未据此宣称全设备兼容或完整发布验收。

## 依赖许可

以下是 2.11.5 的历史核验记录，不能作为当前 2.11.6 制品已重新核验的证据；本次文档审计未改动许可正文。Zip4j 2.11.5 的 Maven POM 声明 Apache License 2.0，已核对实际解析 JAR/POM；JAR 不包含额外 LICENSE/NOTICE 条目。许可正文见 [Apache-2.0](../licenses/zip4j-Apache-2.0.txt)，来源为 Apache 官方许可文本；版本来源：[Maven POM](https://repo.maven.apache.org/maven2/net/lingala/zip4j/zip4j/2.11.5/zip4j-2.11.5.pom)。未拷贝上游实现源码。
