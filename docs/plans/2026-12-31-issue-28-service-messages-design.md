# 服务信息折叠与发件方资料联动设计（Issue #28）

## 1. 背景与目标

针对 GitHub Issue #28 提出的「自动折叠服务通知、保持个人会话独立展示，并支持分组批量操作」诉求，本文定义 Pixel Text **「服务信息」** 功能的端侧设计与实施方案，同时补齐发件方资料库的激活链路与定时检测更新。

### 核心目标

- **纯号码与身份分类，不依赖正文规则**：完全避开短信正文关键词与正则解析，杜绝高维护成本和个人聊天误折风险。
- **盘活发件方资料库**：将发件方资料包作为开启「服务信息」的前置条件，并在开启时提供原地下载闭环；补齐定时检测更新对发件方资料的检查。
- **首页克制收纳（Telegram 式归档体验）**：开启后「服务信息」固定显示在首页第 1 行，可随时收起到右上角更多菜单的二级入口，并可随时恢复置顶。
- **完整分组批量操作**：支持仅标记服务信息已读、多选操作、手动纠正归属，以及带条数展示、二次确认和撤销窗口的「清空服务信息」。
- **按场景智能推荐**：当本地检测到首页确有较多服务号会话时，通过非阻塞内联卡片温和提示用户开启并下载资料，支持永久关闭与自动过期。

### 产品边界（不做什么）

- **不读短信正文、不新增内容分类模型或关键词规则**：不区分“服务通知 / 验证码 / 营销”三套首页分组，避免与既有底部「验证码」Tab 及二分类骚扰模型职责重叠，也避免国内 `1069` 混发通道归属冲突。
- **不自动删除短信、不抑制重要通知提醒**：归类只影响首页会话展示位置，保留全部原文、智能卡片、验证码快捷复制与既有系统通知。
- **第一期不做物理回收站**：Android Telephony Provider 无系统回收站，真删无法无损恢复彩信与原始元数据；批量删除与清空采用“条数二次确认 + 延长撤销窗口”保障安全。
- **不扩大联网范围**：联网仍限于既有的 Hub manifest 查询与用户确认后的资料包下载，自动检查只请求 manifest，不上传任何短信、号码或统计数据。

---

## 2. 分类与归属规则

归类单位为**会话（Conversation / Thread）**，完全基于发件人身份与地址形态判定，优先级从高到低如下：

| 优先级 | 判定依据 | 归属结果 | 说明 |
| --- | --- | --- | --- |
| 1 | **用户手动覆写**（`service_message_override`） | 按用户指定（`SERVICE` / `PERSONAL`） | 最高优先级，覆盖其他一切判定，可随时恢复默认 |
| 2 | **多收件人会话（群聊）** | 个人（不折叠） | 含多个收件地址的群组彩信/短信始终保留在首页 |
| 3 | **系统通讯录命中**（`ContactDataSource`） | 个人（不折叠） | 用户主动保存过的联系人（含工作联系人）一律不折 |
| 4 | **发件方资料库命中**（`SenderProfileRepository`） | **服务信息（折叠）** | 精确匹配 active generation 中的官方服务号 |
| 5 | **号码形态兜底**（纯地址规则，不读正文） | 见下表 | 覆盖资料库未穷举的动态扩展通道号（如 `1069xxxx`） |

群聊覆写只使用系统线程映射出的完整真实成员地址。增量同步为新建及刷新过的线程批量补齐缺失的线程和规范地址。线程信息暂缺时只统计去重后的 TO、CC、BCC，单个收件方与 FROM 组成的单人彩信仍按单聊处理。当彩信主记录早于地址行到达时，仅用系统已确认的单聊成员补足缺失的对端，避免将本机 TO 当作发件人。多个收件方仅用于暂时豁免群聊，映射完整前不生成包含本机号码的覆写键。

### 2.1 号码形态兜底规则

先对原始 `address` 做只用于形态识别的临时清洗（不修改存储地址，不影响 `SenderProfileRepository` 的逐字精确匹配）：去除空白、`-`、`()`，若以 `+86` 或 `0086` 开头则记录剥离国家码后的国内号码 `domestic`。

- **明确豁免（判定为个人，不折叠）**：
  - 标准中国大陆 11 位手机号：`domestic` 匹配 `^1[3-9]\d{9}$`；
  - 带国内区号的常规固定电话（`0[1-9]\d{8,11}`，总长度为 10~13 位）；
  - 国际标准长号（`+` 开头且非中国区号、纯数字长度 ≥ 10 的常规个人号码）。
- **判定为「服务信息」（折叠）**：
  - **通道号**：`domestic` 以 `106` 开头（涵盖 `1065`/`1068`/`1069` 等所有长度的运营商 SP/网关扩展号）；
  - **常见服务短号及扩展码**：
    - 运营商/客服短号：`100\d{2,}`（如 `10086`/`10010`/`10000` 及其扩展尾号）、`101\d{2,}`；
    - 银行/金融/大型机构短号：`95\d{3,}`、`96\d{3,}`；
    - 政务/公共服务热线：`123\d{2,}`（如 `12306`/`12315`/`12345`）；
    - 中国大陆 10 位企业热线，匹配 `^(?:400|800)\d{7}$`（如 `4001234567`、`8001234567`）；
    - 其他 3~8 位纯数字短号（如 `11183`、`40012345`）；
  - **字母发件人（Alphanumeric Sender ID）**：包含 ASCII 字母的发件标识（如 `Google`、`Apple`、`CMCC`、`BankOfChina`）。
- **其余未命中情况**：默认按**个人会话（不折叠）**处理，坚持“宁可漏折、不错折个人消息”原则。

> 说明：国内用户经常需要向 `10086` 发指令或向 `1069` 回复 `TD`，因此**不把“用户曾发过消息”作为自动豁免条件**；如确实需要让某服务号独立展示，通过手动「移出服务信息」解决。

### 2.2 与既有功能的边界关系

| 既有能力 | 交互与边界 |
| --- | --- |
| **骚扰隔离**（`spamIsolationEnabled`） | 开启骚扰隔离时，已判为骚扰的消息/会话仍由骚扰拦截列表接管，不重复出现在「服务信息」中；关闭骚扰隔离时，按会话级正常参与判定。 |
| **已归档会话**（`archived_conversation`） | 已归档的会话不进入首页也不进入「服务信息」；取消归档后按当前规则自动回到个人列表或「服务信息」。 |
| **底部「验证码」Tab** | 保持完全独立，不受「服务信息」折叠开关影响。 |
| **全局搜索** | 保持搜索全部短信（含已折叠的服务信息），点击结果正常进入会话详情。 |
| **系统通知与角标** | 折叠不改变新短信通知行为；底部导航未读角标与 Smartspacer（`UnreadSmsCounter`）继续计入未读服务信息，不吞掉重要提醒。 |

---

## 3. 发件方资料前置条件与实时刷新

### 3.1 开启前置条件与原地下载闭环

用户开启「服务信息」共有两个入口：**设置页开关**与**首页智能推荐卡片**。两者共用同一套前置检查与下载闭环状态机：

1. **检查本地资料版本**：调用 `senderProfileRepository.currentVersion()`。
2. **本地已有资料**（非空）：直接写入 `serviceMessagesFoldEnabled = true`，立即生效。
3. **本地尚无资料**（为空）：不直接打开开关，弹出 Material 3 确认弹窗/Sheet：
   - 标题：`启用服务信息`
   - 说明：`服务信息需要下载本地发件方资料库，用于识别银行、运营商、快递等常见服务号码并显示机构名称与头像。匹配全程在本地完成。`
   - 按钮：「下载并开启」 / 「取消」。
4. **原地下载安装**：
   - 点击「下载并开启」后，直接调用 `senderProfileRepository.checkUpdate()` 与 `install(manifest)`，在弹窗内展示下载/校验/导入进度；
   - 安装成功后，自动开启 `serviceMessagesFoldEnabled = true`、关闭弹窗、关闭推荐卡片，首页立即切换为折叠视图；
   - 若网络失败、服务端返回 `204`（无可用版本）或 App 版本不满足最低要求，弹窗展示明确错误与「重试」按钮，开关保持关闭。

### 3.2 备份恢复后的缺资料兜底

发件方资料包不进入备份文件。若用户在新设备恢复备份时还原了 `serviceMessagesFoldEnabled = true` 但尚未下载资料包：
- 号码形态兜底仍保持可用，不强制关闭用户设置；
- 在「服务信息」二级页顶部展示一条可操作的轻量提示条（非弹窗）：`尚未下载发件方资料，下载后可补充机构名称、头像与更多服务号识别` +「立即下载」，点击走同一套原地下载安装流程，完成后横幅自动消失。

### 3.3 补齐发件方资料表变更通知

目前 `MessageRepositoryImpl.getAllConversations()` 未监听发件方资料库变化，安装新资料包后首页不会自动重算。本次需同步补齐：
- 在 `SenderProfileDao`（`ConversationCacheDatabase`）新增 `observeActiveVersion(): Flow<String?>`（监听 `sender_profile_state`）；
- 在 `SenderProfileRepository` 暴露 `observeActiveVersion(): Flow<String?>`；
- 在 `MessageRepositoryImpl.getAllConversations()` 的 `combine` 中加入 `senderProfileRepository.observeActiveVersion()` 和 `serviceMessageOverrideDao.observeAll()`，确保资料包下载/更新或用户手动纠正后，首页与服务信息页立即自动刷新。

---

## 4. 首页展示与 Telegram 式收起交互

### 4.1 两种展示形态

当 `serviceMessagesFoldEnabled == true` 时，通过 `serviceMessagesCollapsedToMenu` 控制入口位置：

1. **置顶第 1 行模式（默认，`collapsedToMenu = false`）**
   - 固定在首页会话列表第 1 行（若有提示卡片位于卡片下方，始终在所有普通会话之上，不随时间下沉）。
   - **当服务信息分组内有 ≥ 1 个会话时显示**：
     - 左侧 48dp 圆形图标容器：使用主题语义色 `secondaryContainer` / `onSecondaryContainer`，图标采用 `Icons.Rounded.NotificationsNone` 或 `Icons.Rounded.MarkunreadMailbox`；存在未读时在右上角显示与普通会话一致的未读指示点（或右侧显示未读计数徽标 `Badge`）。
     - 第一行：左侧标题 `服务信息`（有未读时加粗），右侧显示组内最新一条消息的短时间。
     - 第二行：展示 `最新发件方名称：最新消息摘要`（单行省略，大字体最多两行），并在右侧显示未读数字胶囊（`unreadCount > 0` 时展示，`> 99` 显示 `99+`）。
     - 样式适配 `ResolvedConversationListStyle`（卡片/边到边布局、边框/分割线、紧凑度、暗色与动态取色）。
   - **当服务信息分组为空（0 条会话）时**：首页不占第 1 行，避免出现空折叠行；右上角菜单仍保留「服务信息」入口（进入显示空态）。一旦收到新服务信息，第 1 行自动出现。
   - **第 1 行交互**（不参与普通会话多选）：
     - **点击**：进入「服务信息」二级页；
     - **长按**（弹出锚定 `DropdownMenu`）：
       - 「全部标为已读」（仅当分组未读数 > 0 时显示）
       - 「收起到右上角菜单」（将 `collapsedToMenu = true`，并弹 Snackbar：`已收起到右上角菜单` +「撤销」）
     - **左滑快捷收起**（可选增强，类似 Telegram 归档行左滑隐藏）：若不与普通会话自定义滑动冲突，第一行专属支持「左滑收起到菜单」，并配 Snackbar 撤销；长按菜单始终可用，保证可发现性与无障碍可操作性。

2. **收起到右上角菜单模式（`collapsedToMenu = true`）**
   - 首页不显示「服务信息」第 1 行，顶部直接展示个人会话。
   - 首页右上角更多菜单（`HomeOverflowMenuButton`）在「已归档会话」「骚扰信息」旁显示「服务信息」二级入口；当存在未读服务信息时，在菜单项右侧展示未读数徽标（如 `12` / `99+`）。
   - **还原置顶路径**：
     - 在「服务信息」二级页右上角更多菜单中提供「固定到首页顶部」（当 `collapsedToMenu = true` 时）或「收起到首页菜单」（当 `collapsedToMenu = false` 时）；
     - 在「设置 → 消息 → 服务信息」中同步提供开关。

---

## 5. 「服务信息」二级页与批量操作

新增独立路由 `service_messages` 及 `ServiceMessageListScreen` / `ServiceMessageListViewModel`（结构对齐 [`ArchivedConversationListScreen.kt`](file:///D:/projects/PixelText/app/src/main/java/vip/mystery0/pixel/text/ui/screen/ArchivedConversationListScreen.kt) 与 `ConversationListScreen`）。

### 5.1 基础浏览与单会话体验

- 列表展示所有归类为「服务信息」的未归档（且开启隔离时非骚扰）会话，按最新消息时间倒序排列。
- 完整保留：发件方头像与名称、时间、MMS 标签、下拉刷新、左右滑动快捷操作（沿用用户手势设置）、点击进入 `ConversationDetailScreen`（保留原文、智能卡片、验证码一键复制与回复）。
- 空状态复用 `AppEmptyState`（搭配现有风格插画与简短文案，如 `暂无服务信息`）。

### 5.2 手动纠正归属

- **移出服务信息（变为个人会话）**：
  - 入口：服务信息页长按进入多选后的顶部操作栏「移出服务信息」按钮；以及从服务信息进入的会话详情页右上角更多菜单「移出服务信息」。
  - 行为：写入 `service_message_override(addressKey, PERSONAL)`，会话立即从分组移回首页，弹 Snackbar `已移至首页，后续不再自动折叠` +「撤销」。
- **移入服务信息**：
  - 入口：首页普通会话多选操作栏的溢出/次级动作（或会话详情页更多菜单），仅当 `serviceMessagesFoldEnabled == true` 时可见。
  - 行为：写入 `service_message_override(addressKey, SERVICE)`，会话立即折叠进「服务信息」，弹 Snackbar `已移入服务信息` +「撤销」。

### 5.3 分组批量操作

| 操作 | 入口位置 | 作用范围与安全保护 |
| --- | --- | --- |
| **本组一键已读** | 1. 服务信息页右上角更多菜单<br>2. 首页「服务信息」行长按菜单 | 仅对服务信息分组内未读的 `threadIds` 调用 `markThreadsAsRead`，展示进度与结果 Snackbar，**绝不影响**首页个人会话或归档会话。 |
| **首页「全部已读」** | 首页右上角更多菜单 | 若同时存在未读个人会话与未读服务信息，继续作用于全部未归档非骚扰会话（与未读角标口径一致）；用户想单独清服务信息未读时使用上述两个专属入口。 |
| **多选批量已读 / 归档 / 删除** | 服务信息页长按多选 TopAppBar | 批量删除弹二次确认（显示选中会话数）+ 3 秒 Snackbar 撤销（隐藏待删，超时真删）。 |
| **清空服务信息** | 服务信息页右上角更多菜单（分组非空时启用） | 1. 先从本地镜像精确统计本组会话数 `threadCount` 与消息总数 `messageCount`（剔除已归档与隔离骚扰）；<br>2. 弹出高危确认弹窗（`error` 语义确认按钮）：`清空所有服务信息？将永久删除 {threadCount} 个服务信息会话（共 {messageCount} 条短信），不影响个人联系人与已归档会话`；<br>3. 确认后立即隐藏这批会话，弹出 **5 秒** 带「撤销」按钮的 Snackbar；若点击撤销则恢复展示、不执行任何删除；倒计时结束未撤销才调用 `repository.deleteThreads(snapshot)`（严格限定确认瞬间快照的 `threadIds`，不误删确认期间新收到的消息）。 |

删除与清空由应用进程内共享的协调器管理。确认删除或完成左滑统计时，以单调时钟固定 3 秒截止时间，清空为 5 秒。首页和服务信息页同步隐藏待删线程，当前可见页面在剩余时间内提供撤销。旋转屏幕、进入详情、返回首页均不重新计时。到期后协调器自行提交原快照并刷新，提交前再次核对消息身份和当前分组资格。进程退出后不恢复未提交的删除。

应用内先取得镜像同步锁，再执行系统删除，防止通知触发的后台对账抢先扫描部分删除的消息。删除后在锁内按每批最多 500 条复查系统 ID 并立即清理镜像，外部删除由完整对账按每批最多 200 条复查。查询失败时保留消息并登记重试。每批先清理对应的派生索引，再在同一镜像事务中核对本地行、系统 ID 与版本，登记附件清理任务并删除匹配行。事务提交后只通知实际删除成功的消息。

---

## 6. 首页智能推荐提示卡片

为帮助不知道发件方资料库与折叠功能的用户自然发现该能力，设计一套独立的本地推荐策略，遵循 [`ui-design.md`](file:///D:/projects/PixelText/docs/development/ui-design.md) 与既有 [`EngagementPromptCard.kt`](file:///D:/projects/PixelText/app/src/main/java/vip/mystery0/pixel/text/ui/component/EngagementPromptCard.kt) 的克制原则。

### 6.1 触发条件（全部满足才具备展示资格）

1. **功能未开启**：`serviceMessagesFoldEnabled == false`。
2. **未退出且未过期**：用户未关闭过本卡片，且自首次真实展示起未超过 7 天。
3. **运行态就绪**：已获得短信权限、镜像数据初始化已完成（`initialization.isCurrent == true`）、首页列表加载成功。
4. **避免首次冷启动打扰**：至少经历过 1 次前后台切换或第 2 次打开首页（记录 `homeVisits >= 2`），不抢占新用户第一眼体验。
5. **本地痛点门槛达标**（纯按会话地址与通讯录统计，不读正文）：
   - 首页未归档非骚扰会话中，按第 2 节规则计算出的候选服务信息会话数 `candidateCount` 满足以下任一条件：
     - `candidateCount >= 8` 且普通个人会话数 `personalCount >= 1`；
     - 或前 20 条最新会话中 `candidateCount >= 6` 且 `personalCount >= 1`（说明最近首页已被服务号明显穿插）；
     - 或 `candidateCount >= 12`（即使几乎没有个人会话，数量过多时也值得收纳）。
6. **页面互斥**：当前不处于多选模式、无权限弹窗、无删除确认弹窗、无全部已读进度、且「支持与评价」卡片（`EngagementPromptCard`）当前未展示（两个内联卡片绝不同屏出现；若两者同时达标，优先让已达标的 `EngagementPromptCard` 走完或优先服务信息，二者按单一优先级裁决）。

### 6.2 卡片文案与闭环

采用与 `EngagementPromptCard` 同等级的 `surfaceContainerHigh` 内联卡片，置放于首页 `LazyColumn` 顶部：

- **标题**：`整理首页服务信息`
- **正文**：
  - 未安装发件方资料时：`当前有 {N} 个服务与通知会话。开启「服务信息」并下载本地发件方资料，可自动折叠收纳并显示机构名称与头像。`
  - 已安装发件方资料时：`当前有 {N} 个服务与通知会话。开启「服务信息」，可将它们收纳至首页顶部一行，让个人对话更清晰。`
- **操作按钮**：
  - 主按钮（`FilledTonalButton`）：`下载并开启`（已有资料时为 `立即开启`）
  - 次按钮（`OutlinedButton`）：`暂不开启`
  - 右上角：`Icons.Rounded.Close` 关闭图标

### 6.3 退出与存储

- 使用独立本地 `SharedPreferences`（`service_message_prompt`），仅存 `home_visits`、`first_shown_at`、`dismissed`，不进备份、不上传；存储异常时 fail-closed（停止自动提示）。
- 仅在卡片真正进入列表视口（`visibleItemsInfo`）后才记录 `first_shown_at`。
- 用户点击「关闭」「暂不开启」，或成功开启「服务信息」后，永久写入 `dismissed = true`，不再自动提示。

---

## 7. 补齐定时检测更新（发件方资料）

### 7.1 `ResourceUpdateCheckWorker` 双路检查

改造 [`ResourceUpdateCheckWorker.kt`](file:///D:/projects/PixelText/app/src/main/java/vip/mystery0/pixel/text/worker/ResourceUpdateCheckWorker.kt)，在 `resourceAutoCheckEnabled == true` 时分别检查两路清单（只拉 manifest，不自动下载）：

1. **规则与骚扰模型**：`hubResourceRepository.checkResourceUpdateAvailability()`（保持现有逻辑）。
2. **发件方资料**：仅当 `senderProfileRepository.currentVersion() != null || settingsRepository.isServiceMessagesFoldEnabled()` 时执行 `senderProfileRepository.checkUpdate()`。
   - 理由：未安装发件方资料且未开启「服务信息」的用户，不应因开启了规则自动检查而频繁收到发件方资料更新通知。
3. **独立容错与重试**：
   - 两路分别 `runCatching`，互不阻断；服务端返回 `204` 或 `NoUpdate` 视为成功无更新。
   - 至少一路成功即更新 `resourceAutoCheckLastCheckedAt` 并依据可用结果展示/取消通知；仅当所有待检查链路均发生异常时返回 `Result.retry()`。

### 7.2 通知合并与直达交互

改造 [`ResourceUpdateNotificationHelper.kt`](file:///D:/projects/PixelText/app/src/main/java/vip/mystery0/pixel/text/notification/ResourceUpdateNotificationHelper.kt)、[`MainActivity.kt`](file:///D:/projects/PixelText/app/src/main/java/vip/mystery0/pixel/text/MainActivity.kt) 与 [`AppNavigation.kt`](file:///D:/projects/PixelText/app/src/main/java/vip/mystery0/pixel/text/ui/AppNavigation.kt)：

- 复用 `CHANNEL_ID_RESOURCE_UPDATES` 与单一通知 ID，聚合为一条 `CombinedResourceUpdateSummary`：
  - **仅规则/模型有更新**：文案与现有保持一致；点击进入设置 `RESOURCES` 页触发 `checkResourceUpdates()`。
  - **仅发件方资料有更新**：标题 `发件方资料有可用更新`，副标题展示版本号 `发件方资料 {version}`；点击进入设置 `RESOURCES` 页触发 `checkSenderProfileUpdates()`。
  - **两者同时有更新**：标题 `离线资源与发件方资料有可用更新`，副标题汇总版本号；点击进入设置 `RESOURCES` 页同时发起检查（或在页面内分别展示可更新提示，避免弹窗互相覆盖：优先展示聚合/顺序确认，或在「离线资源」卡片区直接呈现两项可更新状态由用户分别点击安装）。
- `MainActivity` 新增 `EXTRA_TRIGGER_SENDER_PROFILE_UPDATE_CHECK`，`SettingsDeepLink` 增加 `triggerSenderProfileUpdateCheck: Boolean`。
- 更新设置页「自动检查资源更新」的副标题文案，明确包含“规则、模型与发件方资料”。
- 同步更新 [`2026-08-12-cloud-sender-profile-app-design.md`](file:///D:/projects/PixelText/docs/plans/2026-08-12-cloud-sender-profile-app-design.md) 中“第一版仅手动更新”与“未订阅资料表变更”的状态说明。

---

## 8. 架构分层与数据变更清单

### 8.1 Domain 层

- `domain/service/ServiceMessageClassifier.kt`（纯 Kotlin，不依赖 Android Framework）：
  - 实现第 2 节号码清洗、形态判定与优先级合并逻辑；
  - 输出 `ServiceMessageDecision(isService: Boolean, source: ServiceMessageSource)`（`MANUAL_SERVICE`、`MANUAL_PERSONAL`、`GROUP_CHAT`、`CONTACT`、`SENDER_PROFILE`、`NUMBER_PATTERN`、`DEFAULT_PERSONAL`）。
- `domain/service/ServiceMessageOverride.kt`：手动覆写枚举（`SERVICE` / `PERSONAL`）与地址规范化 Key 规则。
- `domain/service/ServiceMessagePromptPolicy.kt`：纯策略对象，计算推荐卡片资格、候选阈值与 7 天过期逻辑。
- `domain/model/ServiceMessageSummary.kt`：首页第 1 行折叠摘要模型（`conversationCount`、`unreadCount`、`latestTimestamp`、`latestDisplayName`、`latestSnippet`、`latestIsMms`、`threadIds`）。
- `domain/settings/AppSettingsRepository.kt`：新增两个设置字段：
  - `serviceMessagesFoldEnabled: Boolean = false`（键 `service_messages_fold_enabled`）
  - `serviceMessagesCollapsedToMenu: Boolean = false`（键 `service_messages_collapsed_to_menu`）

### 8.2 Data 层

- **`MessageMirrorDatabase`（v7 → v8，显式 `MIGRATION_7_8`，禁止破坏性重建）**：
  - 新增实体 `ServiceMessageOverrideEntity`（表名 `service_message_override`）：
    - `@PrimaryKey val addressKey: String`（使用规范化地址键，跨删除/重建线程保持有效）
    - `val classification: String`（`SERVICE` / `PERSONAL`）
    - `val updatedAt: Long`
  - 新增 `ServiceMessageOverrideDao`：`observeAll(): Flow<List<ServiceMessageOverrideEntity>>`、`upsert(...)`、`delete(addressKeys)`、`getAll()`。
- **`ConversationCacheDatabase`（不升版本，仅增 DAO 查询）**：
  - `SenderProfileDao` 新增 `observeActiveVersion(): Flow<String?>`。
- **`MessageRepositoryImpl`**：
  - 拆分/扩展会话分类投影：在 `enrichWithSenderProfiles` 阶段同时已知 `contactNames`、`profiles`、`overrides`，一次性为每条 `ConversationModel` 计算归属，零额外 DB 往返、零正文解析；
  - 暴露或派生出首页普通会话列表 + `ServiceMessageSummary` + 服务信息会话列表（以及分组精确消息条数统计方法 `countMessagesInThreads(threadIds)` 供清空确认弹窗使用）；
  - 新增 `setServiceMessageOverride(addresses, classification)` 与 `clearServiceMessageOverride(addresses)`。
- **`ServiceMessagePromptRepositoryImpl`**：独立 SharedPreferences 存储推荐卡片状态（对齐 `EngagementPromptRepositoryImpl`）。
- **备份兼容（`data/backup/BackupPreferenceSpecs.kt`）**：
  - 将 `service_messages_fold_enabled` 与 `service_messages_collapsed_to_menu` 加入 `PORTABLE_PREFERENCE_SHAPES` 及 `OPTIONAL_PORTABLE_PREFERENCE_KEYS`（保证旧版备份文件无损恢复）；
  - 评估是否将 `service_message_override` 纳入备份包（若不升级备份主 schema，一期先备份两项偏好设置，并在 `docs/development/backup-format.md` 中说明手动分类覆写暂不随备份迁移或随下一版 schema 纳入）。

### 8.3 UI 与 ViewModel 层

- **设置页（`SettingsCategory.MESSAGES`）**：
  - 新增「服务信息」分组/条目：
    - 开关：`折叠服务信息`（点击开启走前置资料检查与下载闭环）；
    - 开关（依赖上项开启）：`固定在首页顶部`（对应 `!serviceMessagesCollapsedToMenu`，关闭即收起到首页右上角菜单）。
- **首页（`ConversationListScreen` & `ConversationListViewModel`）**：
  - 暴露折叠后的首页状态（`personalConversations`、`serviceSummary`、`showServiceEntryAtTop`、`showServiceEntryInMenu`、`serviceUnreadCount`）；
  - 接入 `ServiceMessagePromptCard` 与原地下发资料弹窗（复用共享 `ServiceMessageEnableCoordinator` / ViewModel 动作）；
  - 第 1 行新增 `ServiceMessagesPinnedRow`，右上角 `HomeOverflowMenuButton` 按状态展示「服务信息」及未读数；
  - 首页多选操作栏在功能开启时提供「移入服务信息」。
- **服务信息页（`ServiceMessageListScreen` & `ServiceMessageListViewModel`）**：
  - 顶部栏支持返回、多选（标为已读 / 移出服务信息 / 归档 / 删除）、更多菜单（全部标为已读 / 固定到首页顶部或收起到首页菜单 / 清空服务信息）；
  - 顶部在“开启但无本地发件方资料”时展示轻量补下横幅；
  - 清空服务信息弹窗先异步读取本组 `threadCount` 与 `messageCount`，确认后走 5 秒隐藏 + Snackbar 撤销删除。
- **会话详情页（`ConversationDetailScreen`）**：
  - 当 `serviceMessagesFoldEnabled == true` 时，右上角更多菜单根据当前归属展示「移出服务信息」或「移入服务信息」。

---

## 9. 分阶段实施顺序

1. **阶段一：Domain 分类引擎与数据库基础**
   - 实现 `ServiceMessageClassifier`、手动覆写实体与 `MIGRATION_7_8`、`SenderProfileDao.observeActiveVersion()`、`AppSettings` 新键与备份偏好兼容。
2. **阶段二：定时更新检测补齐**
   - 改造 `ResourceUpdateCheckWorker`、`ResourceUpdateNotificationHelper`、`MainActivity` / `AppNavigation` / `SettingsScreen` 深链处理与设置文案。
3. **阶段三：服务信息核心交互（前置下载 + 首页置顶/收起 + 二级页与批量操作）**
   - 完成开启前置下载闭环、首页第 1 行折叠卡片与菜单收起/恢复、二级页列表、手动纠正、本组一键已读与清空服务信息二次确认+撤销。
4. **阶段四：首页智能推荐卡片**
   - 实现 `ServiceMessagePromptPolicy`、`ServiceMessagePromptRepositoryImpl`、卡片组件与与 `EngagementPromptCard` 的互斥调度。
5. **阶段五：文档同步与验证**
   - 同步更新 `README.md`、`PRIVACY.md`（若文案需要补充自动检查清单范围）、`docs/plans/2026-08-12-cloud-sender-profile-app-design.md` 及备份说明；完成编译、Lint 与真机/模拟器验收。

---

## 10. 验收清单

本次按用户要求新增并验证了 9 个纯 JVM 的 JUnit 4 测试类，指定范围内共 80 项通过，无失败或跳过。测试使用合成数据，撤销窗口通过可控单调时钟和延迟器验证，不依赖真实等待或网络。

| 专项用例 | 数量 | 验收重点 |
| --- | ---: | --- |
| `ServiceMessageClassifierTest` | 8 | 优先级、号码边界与企业热线 |
| `ServiceMessageOverrideAddressKeyTest` | 15 | 单聊与群聊键、收发彩信、本机号排除、增量补齐和不完整映射 |
| `ServiceMessagePromptPolicyTest` | 5 | 推荐门槛、有效期、损坏状态 |
| `BackupPreferenceSpecsTest` | 5 | 偏好导出、校验和旧备份兼容 |
| `ResourceUpdateCheckTest` | 11 | 双资源检查、独立失败、重试与取消 |
| `ServiceMessageSummaryTest` | 7 | 首页分区、未读汇总、操作范围与快照 |
| `ServiceMessageEnableCoordinatorTest` | 8 | 本地已有资料、确认下载、安装失败、取消与防重入 |
| `ServiceMessageListDeletionStateMachineTest` | 10 | 跨页撤销、无人观察时自动提交、过期请求、异常恢复 |
| `MirrorDeletionBatchTest` | 11 | 批量存在性复查、查询失败保留、版本冲突、提交回调和 7,490 条清空分批 |

- **专项构建与测试命令**
  - `./gradlew.bat :app:compileDebugKotlin`
  - `./gradlew.bat :app:testDebugUnitTest --tests "vip.mystery0.pixel.text.domain.service.*" --tests "vip.mystery0.pixel.text.domain.hub.*" --tests "vip.mystery0.pixel.text.domain.model.*" --tests "vip.mystery0.pixel.text.data.backup.*" --tests "vip.mystery0.pixel.text.viewmodel.ServiceMessage*" --tests "vip.mystery0.pixel.text.data.repository.mirror.MirrorDeletionBatchTest"`
  - `./gradlew.bat :app:lintDebug`
  - `./gradlew.bat :app:assembleDebug`
- **功能与交互验收（模拟器 / 真机）**：
  - 无本地发件方资料时开启「服务信息」：弹出下载引导 → 下载安装完成自动开启；断网/失败时保持关闭且提示清晰。
  - 分类准确性：通讯录联系人与 11 位个人手机号不被误折；已命中资料库号、`1069` 动态通道号、`10086`/`95588`/`12306` 短号及字母发件人正确折叠；安装新资料包后首页自动刷新。
  - 置顶与收起：固定第 1 行不随时间下沉；长按可标记已读或收起到右上角菜单（带撤销）；收起后菜单显示入口与未读数；可在二级页和设置页还原置顶；0 条服务信息时不占第 1 行。
  - 手动纠正：移出服务信息后立即回首页且持续生效；移入服务信息立即归入分组；撤销均有效。
  - 彩信与对账检查。收件单人服务彩信在新建线程和完整对账后均可折叠，群聊覆写键始终排除本机号码。
  - 撤销计时检查。清空后返回首页仍能在剩余窗口撤销，进入详情或旋转屏幕后按原截止时间提交，返回列表不重播。
  - 批量操作：本组一键已读不影响首页个人未读；清空服务信息准确显示会话数与消息条数、5 秒内撤销无任何删除、超时后仅删服务信息不伤及个人/归档会话。
  - 智能推荐卡片：未达门槛/首屏不弹出；达门槛后显示真实本地统计数字；与支持评价卡片不重叠；点关闭或开启后永久退出；过期自动隐藏。
  - 定时更新检测：开启自动检查且已装资料或已开服务信息时能检出资料更新并弹出合并通知；未启用且未装资料时不触发资料更新通知；点击通知准确直达设置资源页。
  - 主题与适配：浅色/深色、Dynamic Color、自定义主题背景/边框风格、大字体与无障碍标签显示正常。
