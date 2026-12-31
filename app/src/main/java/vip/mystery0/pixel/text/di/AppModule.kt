package vip.mystery0.pixel.text.di

import java.io.File
import java.util.UUID
import kotlinx.coroutines.launch

import coil3.ImageLoader
import coil3.gif.AnimatedImageDecoder
import vip.mystery0.pixel.text.data.source.mms.MmsMediaMetadataReader
import vip.mystery0.pixel.text.ui.message.mms.MmsPlaybackController
import android.content.ContentResolver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import vip.mystery0.pixel.text.data.db.mirror.MessageMirrorDatabase
import vip.mystery0.pixel.text.data.source.mirror.TelephonyMirrorSource
import vip.mystery0.pixel.text.data.source.mirror.MirrorAttachmentStore
import vip.mystery0.pixel.text.data.repository.mirror.MirrorAttachmentCopier
import vip.mystery0.pixel.text.data.repository.mirror.MessageMirrorSynchronizer
import vip.mystery0.pixel.text.data.repository.mirror.MirrorChangeObserver
import vip.mystery0.pixel.text.data.repository.mirror.MessageMirrorRepositoryImpl
import vip.mystery0.pixel.text.domain.repository.MessageMirrorRepository
import vip.mystery0.pixel.text.data.repository.mms.MmsContentRepositoryImpl
import vip.mystery0.pixel.text.data.source.mms.MmsAttachmentExporter
import vip.mystery0.pixel.text.data.source.mms.MmsPartReader
import vip.mystery0.pixel.text.domain.parser.mms.MmsHtmlParser
import vip.mystery0.pixel.text.domain.parser.mms.MmsContactParser
import vip.mystery0.pixel.text.domain.parser.mms.MmsCalendarParser
import vip.mystery0.pixel.text.domain.repository.MmsContentRepository
import vip.mystery0.pixel.text.domain.model.mirror.MessageTransport
import vip.mystery0.pixel.text.mms.MmsDownloadCoordinator
import vip.mystery0.pixel.text.worker.MessageMirrorScheduler
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidApplication
import org.koin.core.module.dsl.viewModel
import org.koin.core.qualifier.named
import org.koin.dsl.module
import vip.mystery0.pixel.text.data.db.ConversationCacheDatabase
import vip.mystery0.pixel.text.data.repository.AppSettingsRepositoryImpl
import vip.mystery0.pixel.text.data.repository.AppIdentityRepositoryImpl
import vip.mystery0.pixel.text.data.repository.ConversationCacheRepository
import vip.mystery0.pixel.text.data.repository.HubResourceRepository
import vip.mystery0.pixel.text.data.repository.KeywordSpamRepositoryImpl
import vip.mystery0.pixel.text.data.repository.MessageRepositoryImpl
import vip.mystery0.pixel.text.data.repository.SampleReportLocalStore
import vip.mystery0.pixel.text.data.repository.SampleSubmissionRepository
import vip.mystery0.pixel.text.data.repository.SpamRepositoryImpl
import vip.mystery0.pixel.text.data.repository.SenderProfileRepository
import vip.mystery0.pixel.text.data.repository.SharedPreferencesThemeLegacySource
import vip.mystery0.pixel.text.data.repository.ThemeAssetRepositoryImpl
import vip.mystery0.pixel.text.data.repository.ThemeConfigurationRepositoryImpl
import vip.mystery0.pixel.text.data.repository.ThemeLibraryRepositoryImpl
import vip.mystery0.pixel.text.data.theme.ThemeAssetStore
import vip.mystery0.pixel.text.data.theme.ThemeLibraryStorage
import vip.mystery0.pixel.text.data.theme.ThemePhotoReader
import vip.mystery0.pixel.text.data.theme.createThemeMoshi
import vip.mystery0.pixel.text.data.repository.VerificationCodeRepositoryImpl
import vip.mystery0.pixel.text.data.repository.UnreadSmsCounter
import vip.mystery0.pixel.text.data.resource.BundledResourceVersionProvider
import vip.mystery0.pixel.text.data.resource.HubResourceStore
import vip.mystery0.pixel.text.data.resource.SenderProfileStore
import vip.mystery0.pixel.text.data.source.ContactDataSource
import vip.mystery0.pixel.text.data.source.PickedPhoneSource
import vip.mystery0.pixel.text.data.source.PickedPhoneSourceImpl
import vip.mystery0.pixel.text.data.source.PixelTextHubClient
import vip.mystery0.pixel.text.data.source.TelephonyDataSource
import vip.mystery0.pixel.text.domain.parser.MessageParser
import vip.mystery0.pixel.text.domain.repository.MessageRepository
import vip.mystery0.pixel.text.domain.repository.VerificationCodeRepository
import vip.mystery0.pixel.text.domain.settings.AppSettingsRepository
import vip.mystery0.pixel.text.domain.settings.AppIdentityRepository
import vip.mystery0.pixel.text.domain.spam.SpamClassifier
import vip.mystery0.pixel.text.domain.spam.SpamClassifierFactory
import vip.mystery0.pixel.text.domain.spam.KeywordSpamRepository
import vip.mystery0.pixel.text.domain.spam.SpamRepository
import vip.mystery0.pixel.text.domain.theme.ThemeAssetRepository
import vip.mystery0.pixel.text.domain.theme.ThemeConfigurationRepository
import vip.mystery0.pixel.text.domain.theme.ThemeLibraryRepository
import vip.mystery0.pixel.text.smartspacer.SmartspacerSmsRepository
import vip.mystery0.pixel.text.smartspacer.UnreadSmsComplicationSettingsRepository
import vip.mystery0.pixel.text.ui.message.search.SearchViewModel
import vip.mystery0.pixel.text.ui.screen.mock.MockMessageFactory
import vip.mystery0.pixel.text.ui.theme.HighTextContrastMonitor
import vip.mystery0.pixel.text.viewmodel.ArchivedConversationListViewModel
import vip.mystery0.pixel.text.viewmodel.ConversationDetailViewModel
import vip.mystery0.pixel.text.viewmodel.ConversationListViewModel
import vip.mystery0.pixel.text.viewmodel.ServiceMessageListDeletionStateMachine
import vip.mystery0.pixel.text.viewmodel.KeywordSpamViewModel
import vip.mystery0.pixel.text.viewmodel.SampleSubmissionViewModel
import vip.mystery0.pixel.text.viewmodel.SampleReportListViewModel
import vip.mystery0.pixel.text.viewmodel.SampleReportDetailViewModel
import vip.mystery0.pixel.text.viewmodel.SettingsViewModel
import vip.mystery0.pixel.text.viewmodel.SpamConversationListViewModel
import vip.mystery0.pixel.text.viewmodel.ThemeEditorViewModel
import vip.mystery0.pixel.text.viewmodel.ThemeLibraryViewModel
import vip.mystery0.pixel.text.viewmodel.VerificationCodeViewModel
import vip.mystery0.pixel.text.viewmodel.UnreadBadgeViewModel
import vip.mystery0.pixel.text.viewmodel.theme.ThemeImageColorExtractor
import vip.mystery0.pixel.text.viewmodel.theme.ThemePhotoColorExtractor
import vip.mystery0.pixel.text.worker.ResourceUpdateScheduler
import vip.mystery0.pixel.text.worker.KeywordSpamRebuildScheduler
import vip.mystery0.pixel.text.worker.VerificationCodeIndexScheduler
import vip.mystery0.pixel.text.worker.VerificationCodeCleanupScheduler

val appModule = module {
    includes(themePackageModule)
    single<vip.mystery0.pixel.text.domain.repository.EngagementPromptRepository> {
        vip.mystery0.pixel.text.data.repository.EngagementPromptRepositoryImpl(androidContext())
    }
    viewModel { vip.mystery0.pixel.text.viewmodel.EngagementPromptViewModel(get()) }
    single<vip.mystery0.pixel.text.domain.repository.DeveloperSupportRepository> {
        vip.mystery0.pixel.text.data.repository.DeveloperSupportRepositoryImpl(androidContext())
    }
    viewModel { vip.mystery0.pixel.text.viewmodel.DeveloperSupportViewModel(get()) }
    single<ContentResolver> { androidContext().contentResolver }
    single { vip.mystery0.pixel.text.data.db.outgoing.OutgoingMmsDatabase.create(androidContext()) }
    single { vip.mystery0.pixel.text.data.repository.OutgoingMmsRepository(get()) }
    single { vip.mystery0.pixel.text.mms.outgoing.MmsPayloadStore(androidContext()) }
    single { vip.mystery0.pixel.text.mms.outgoing.MmsAttachmentPreparer(androidContext(), get()) }
    single { vip.mystery0.pixel.text.data.source.mms.MmsContactExporter(androidContext()) }
    single { vip.mystery0.pixel.text.mms.outgoing.MmsSendPolicyResolver(androidContext()) }
    single { vip.mystery0.pixel.text.mms.outgoing.MmsSendPduComposer(androidContext(), get()) }
    single { vip.mystery0.pixel.text.mms.outgoing.MmsOutgoingProviderWriter(androidContext()) }
    single<vip.mystery0.pixel.text.mms.outgoing.MmsPlatformTransport> { vip.mystery0.pixel.text.mms.outgoing.AndroidMmsPlatformTransport() }
    single { vip.mystery0.pixel.text.mms.outgoing.MmsSendCoordinator(androidContext(), get(), get(), get(), get(), get(), get(), get(), get(), get()) }
    viewModel { vip.mystery0.pixel.text.viewmodel.MmsComposerViewModel(androidApplication(), get(), get(), get(), get(), get()) }

    single { AppSettingsRepositoryImpl(androidContext()) }
    single<AppSettingsRepository> { get<AppSettingsRepositoryImpl>() }
    single<AppIdentityRepository> { AppIdentityRepositoryImpl(androidContext()) }
    viewModel { vip.mystery0.pixel.text.viewmodel.AppIdentityViewModel(get()) }
    single { vip.mystery0.pixel.text.data.backup.RestoreSafetyCoordinator(androidContext()) }
    single { vip.mystery0.pixel.text.data.backup.AppDatabaseSnapshotter(get()) }
    single { vip.mystery0.pixel.text.data.backup.BackupDatabaseReader(get()) }
    single { vip.mystery0.pixel.text.data.backup.BackupArchiveCodec(androidContext()) }
    single { vip.mystery0.pixel.text.data.backup.BackupSettingsMapper(
        androidContext(), get(), get(), get(), get(),
        vip.mystery0.pixel.text.data.backup.AndroidThemeBackupImageValidator(),
    ) }
    single { vip.mystery0.pixel.text.data.backup.BackupRuleStore(get<vip.mystery0.pixel.text.domain.spam.SenderWhitelistRepository>() as vip.mystery0.pixel.text.data.repository.SenderWhitelistRepositoryImpl) }
    single { vip.mystery0.pixel.text.data.backup.SmsRestoreDataSource(androidContext(), get(), get(), get(), get()) }
    single<vip.mystery0.pixel.text.domain.backup.BackupRepository> {
        vip.mystery0.pixel.text.data.repository.BackupRepositoryImpl(
            context = androidContext(),
            codec = get(),
            snapshots = get(),
            reader = get(),
            settings = get(),
            rules = get(),
            sms = get(),
            safety = get(),
            synchronizer = get(),
            appSettings = get(),
            verification = get(),
            keywords = get(),
            initializationGuard = get(),
            spamImporter = get(),
            restoreSync = get(),
            mirrorScheduler = get(),
        )
    }
    viewModel { vip.mystery0.pixel.text.viewmodel.BackupViewModel(get()) }
    single(named("themeLibraryScope")) { CoroutineScope(SupervisorJob() + Dispatchers.IO) }
    single {
        ThemeAssetStore(
            assetsDir = File(androidContext().filesDir, "theme_assets"),
            draftsDir = File(androidContext().cacheDir, "theme_drafts"),
        )
    }
    single<ThemeAssetRepository> { ThemeAssetRepositoryImpl(androidContext(), get()) }
    single {
        ThemeLibraryStorage(
            rootDir = File(androidContext().filesDir, "theme_library"),
            moshi = createThemeMoshi(),
            legacySource = SharedPreferencesThemeLegacySource(androidContext()),
            newThemeId = { "custom_${UUID.randomUUID()}" },
            installedAt = { System.currentTimeMillis() },
        )
    }
    single<ThemeLibraryRepository>(createdAtStart = true) {
        ThemeLibraryRepositoryImpl(get(), get(), get(named("themeLibraryScope"))).apply { start() }
    }
    single<ThemeConfigurationRepository> {
        ThemeConfigurationRepositoryImpl(get(), get(named("themeLibraryScope")))
    }
    single { HighTextContrastMonitor(androidContext()) }
    single<ThemeImageColorExtractor> { ThemePhotoColorExtractor(ThemePhotoReader(androidContext())::read) }
    single { BundledResourceVersionProvider(androidContext()) }
    single { HubResourceStore(androidContext()) }
    single<vip.mystery0.pixel.text.domain.repository.ServiceMessagePromptRepository> {
        vip.mystery0.pixel.text.data.repository.ServiceMessagePromptRepositoryImpl(androidContext())
    }
    viewModel { vip.mystery0.pixel.text.viewmodel.ServiceMessageEnableViewModel(get(), get(), get()) }
    single { SenderProfileStore(androidContext()) }
    single { PixelTextHubClient(PixelTextHubClient.DEFAULT_BASE_URL) }
    single<vip.mystery0.pixel.text.domain.repository.DiagnosticLogRepository> {
        vip.mystery0.pixel.text.data.repository.DiagnosticLogRepositoryImpl(androidContext(), get())
    }
    single { MessageParser(androidContext(), get()) }
    single { HubResourceRepository(get(), get(), get(), get(), get(), get(),
        activateBundle = { candidate, commit -> get<vip.mystery0.pixel.text.domain.spam.learning.PersonalLearningCoordinator>().activateBundle(candidate, commit) }) }
    single { ResourceUpdateScheduler(androidContext(), get()) }
    single { KeywordSpamRebuildScheduler(androidContext()) }
    single { VerificationCodeIndexScheduler(androidContext()) }
    single { VerificationCodeCleanupScheduler(androidContext(), get()) }
    single { SampleReportLocalStore(androidContext()) }
    single { SampleSubmissionRepository(androidContext(), get(), get(), get(), get()) }
    single { ConversationCacheDatabase.create(androidContext()) }
    single { SenderProfileRepository(get(), get(), get()) }
    single { ContactDataSource(androidContext(), get()) }
    single<PickedPhoneSource> { PickedPhoneSourceImpl(androidContext()) }
    single { TelephonyDataSource(androidContext(), get()) }
    single { vip.mystery0.pixel.text.sms.SmsSendCoordinator(androidContext(), get(), get()) }
    single { MessageMirrorDatabase.create(androidContext()) }
    single { vip.mystery0.pixel.text.data.repository.initialization.DataInitializationRepository(get(), get()) }
    single {
        vip.mystery0.pixel.text.data.repository.initialization.DataInitializationGuard(
            get(),
            get()
        )
    }
    single {
        vip.mystery0.pixel.text.data.repository.initialization.DataInitializationCoordinator(
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get()
        )
    }
    single { vip.mystery0.pixel.text.worker.DataInitializationScheduler(androidContext(), get()) }
    single {
        vip.mystery0.pixel.text.data.repository.initialization.InitializationSpamScanner(
            get()
        )
    }
    single { TelephonyMirrorSource(androidContext()) }
    single { MirrorAttachmentStore(androidContext()) }
    single { MirrorAttachmentCopier(get(), get()) }
    single { MessageMirrorScheduler(androidContext()) }
    single { vip.mystery0.pixel.text.data.repository.mirror.RestoreSyncCoordinator() }
    single { vip.mystery0.pixel.text.mms.MmsReceptionResponseSender(androidContext()) }
    single { vip.mystery0.pixel.text.mms.MmsReceptionNotifications(androidContext(), get(), get(), get()) }
    single { MmsDownloadCoordinator(androidContext(), get(), get()) }
    single { vip.mystery0.pixel.text.mms.MmsIncomingPduHandler(androidContext(), get(), get(), get()) }
    single {
        MessageMirrorSynchronizer(get(), get(), get()).apply {
            onMessageDeletionCommitted = { keys ->
                val mms = keys.filterTo(mutableSetOf()) { it.transport == MessageTransport.MMS }
                if (mms.isNotEmpty()) {
                    val ids = mms.mapTo(mutableSetOf()) { it.sourceId }
                    CoroutineScope(Dispatchers.IO).launch {
                        val outgoing = get<vip.mystery0.pixel.text.data.repository.OutgoingMmsRepository>()
                        outgoing.all().filter { it.sourceId in ids }.forEach { outgoing.markDeleted(it.requestId) }
                        get<vip.mystery0.pixel.text.mms.outgoing.MmsSendCoordinator>().scheduleRecovery()
                    }
                    val content = get<MmsContentRepositoryImpl>()
                    mms.forEach(content::invalidate)
                    get<MmsPlaybackController>().onMessagesDeleted(mms)
                }
            }
            onMessagesDeleted = { keys ->
                val ids = keys.mapTo(mutableSetOf()) { key ->
                    if (key.transport == MessageTransport.SMS) key.sourceId else -key.sourceId
                }
                get<SpamRepository>().delete(ids)
                val smsIds = keys.filter { it.transport == MessageTransport.SMS }.map { it.sourceId }
                if (smsIds.isNotEmpty()) get<VerificationCodeRepository>().deleteMessageIds(smsIds)
            }
        }
    }
    single { vip.mystery0.pixel.text.data.repository.mirror.MessageMirrorIncrementalSynchronizer(get(), get()) }
    single<MessageMirrorRepository> { MessageMirrorRepositoryImpl(get(), get()) }
    single { vip.mystery0.pixel.text.data.db.mirror.MirrorSpamLegacyImporter(androidContext(), get(), get(), get(), get(), get()) }
    single { MmsPartReader() }
    single { MmsHtmlParser() }
    single { MmsContactParser() }
    single { MmsCalendarParser() }
    single { ImageLoader.Builder(androidContext()).components { add(AnimatedImageDecoder.Factory()) }.build() }
    single { MmsMediaMetadataReader(androidContext()) }
    single { MmsPlaybackController(androidContext(), get()) }
    single { MmsAttachmentExporter(androidContext(), get()) }
    single { MmsContentRepositoryImpl(get(), get(), get(), get(), get()) }
    single {
        vip.mystery0.pixel.text.data.repository.mms.MmsTextIndexer(
            get(),
            get(),
            get(),
            get(),
            get()
        )
    }
    single<MmsContentRepository> { get<MmsContentRepositoryImpl>() }
    single {
        MirrorChangeObserver(androidContext(), get(), get(), get(), get(), CoroutineScope(SupervisorJob() + Dispatchers.IO)).apply {
            onDirty = { get<MessageMirrorScheduler>().schedule() }
        }
    }
    single { vip.mystery0.pixel.text.data.db.PersonalLearningDatabase.create(androidContext()) }
    single {
        vip.mystery0.pixel.text.data.repository.PersonalLearningRepositoryImpl(get(), get(), get(), get(), get(),
            refreshKeywords = { ids ->
                // 延迟解析关键词仓库，避免训练仓库和规则仓库互相构造。
                ids.filter { it > 0 }.forEach { id -> get<KeywordSpamRepository>().updateMessageMatch(id) }
            })
    }
    single<vip.mystery0.pixel.text.domain.spam.learning.PersonalLearningRepository> {
        get<vip.mystery0.pixel.text.data.repository.PersonalLearningRepositoryImpl>()
    }
    single { vip.mystery0.pixel.text.worker.PersonalLearningScheduler(androidContext()) }
    single(createdAtStart = true) {
        vip.mystery0.pixel.text.domain.spam.learning.PersonalLearningCoordinator(get(), get(), get(),
            engineFactory = { vip.mystery0.pixel.text.data.spam.learning.TfliteSpamModelEngine(get<HubResourceStore>().currentModelBundle()) },
            candidateEngineFactory = { vip.mystery0.pixel.text.data.spam.learning.TfliteSpamModelEngine(it) },
            onChanged = {
                // 保留最终标记，后台按新模型／学习版本逐条更新，不让列表重新判定。
                if (get<AppSettingsRepository>().isSpamDetectionEnabled()) vip.mystery0.pixel.text.worker.HistoricalSpamScanWorker.schedule(androidContext(), silent = true)
                vip.mystery0.pixel.text.smartspacer.SmartspacerIntegration.notifyChanged(androidContext())
            })
    }
    single { vip.mystery0.pixel.text.data.source.LearningMessageSource(get(), get(), androidContext()) }
    factory { SpamClassifier(vip.mystery0.pixel.text.data.spam.learning.TfliteSpamModelEngine(get<HubResourceStore>().currentModelBundle()), get(), get(),
        recoverParameters = { revision -> get<vip.mystery0.pixel.text.domain.spam.learning.PersonalLearningCoordinator>().invalidatePersonalParameters(revision) }) }
    single<SpamClassifierFactory> {
        SpamClassifierFactory { get<SpamClassifier>() }
    }
    single { vip.mystery0.pixel.text.data.source.WhitelistMessageSource(get(), androidContext()) }
    single { vip.mystery0.pixel.text.data.repository.SenderWhitelistRepositoryImpl(get(), get(), get(), get()) }
    single<vip.mystery0.pixel.text.domain.spam.SenderWhitelistRepository> {
        get<vip.mystery0.pixel.text.data.repository.SenderWhitelistRepositoryImpl>()
    }
    single<SpamRepository> { SpamRepositoryImpl(get(), get(), get(), get(), get(), get(), get(), get(), get(), androidContext()) }
    single { vip.mystery0.pixel.text.data.repository.MirrorSpamScanner(get(), get(), get(), get(), get()) }
    single { KeywordSpamRepositoryImpl(get(), get(), get(), get(), get()) }
    single<KeywordSpamRepository> { get<KeywordSpamRepositoryImpl>() }
    single(createdAtStart = true) { vip.mystery0.pixel.text.worker.SpamModelRefreshObserver(androidContext(), get(), get()) }
    single { UnreadSmsCounter(androidContext(), get(), get(), get()) }
    single<VerificationCodeRepository> {
        VerificationCodeRepositoryImpl(get(), get(), get(), get())
    }
    single { UnreadSmsComplicationSettingsRepository(androidContext()) }
    factory { MockMessageFactory(get()) }
    single { SmartspacerSmsRepository(androidContext(), get(), get(), get(), get(), get()) }
    single {
        ConversationCacheRepository(androidContext(), get(), get(), get(), get(), get())
    }
    single<MessageRepository> {
        MessageRepositoryImpl(
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            get(),
            androidContext()
        )
    }
    viewModel { vip.mystery0.pixel.text.viewmodel.MirrorMessageDetailViewModel(get()) }
    viewModel { vip.mystery0.pixel.text.viewmodel.MmsContentViewModel(get()) }
    viewModel { KeywordSpamViewModel(get(), get()) }
    viewModel { vip.mystery0.pixel.text.viewmodel.SenderWhitelistViewModel(get(), androidApplication()) }
    viewModel { vip.mystery0.pixel.text.viewmodel.ServiceMessageMoveViewModel(get()) }
    single {
        val repository = get<MessageRepository>()
        ServiceMessageListDeletionStateMachine(
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
            snapshot = repository::serviceDeletionSnapshot,
            nowMillis = android.os.SystemClock::elapsedRealtime,
            delayMillis = { kotlinx.coroutines.delay(it) },
            deleteThreads = repository::deleteThreads,
            refresh = repository::refreshConversations,
        )
    }
    viewModel { vip.mystery0.pixel.text.viewmodel.ServiceMessageListViewModel(get(), get(), get(), get(), get()) }
    viewModel { ConversationListViewModel(get(), get(), get(), get(), get()) }
    viewModel { ArchivedConversationListViewModel(get()) }
    viewModel { SpamConversationListViewModel(get(), get(), get(), androidContext()) }
    viewModel { ConversationDetailViewModel(get(), get(), androidApplication(), get(), get(), get(), get(), get()) }
    viewModel {
        ThemeLibraryViewModel(
            libraryRepository = get(),
            assetRepository = get(),
            highTextContrastEnabled = get<HighTextContrastMonitor>().enabled,
        )
    }
    viewModel {
        ThemeEditorViewModel(
            libraryRepository = get(),
            assetRepository = get(),
            colorExtractor = get(),
            highTextContrastEnabled = get<HighTextContrastMonitor>().enabled,
        )
    }
    viewModel { SearchViewModel(get(), get()) }
    viewModel { SettingsViewModel(get(), get(), get(), get(), get(), get(), get(), get()) }
    viewModel { SampleSubmissionViewModel(get()) }
    viewModel { vip.mystery0.pixel.text.viewmodel.PersonalLearningViewModel(get(), get(), get(), get(), get(), get()) }
    viewModel { vip.mystery0.pixel.text.viewmodel.SpamLearningGuideViewModel(get(), get()) }
    viewModel { SampleReportListViewModel(get()) }
    viewModel { SampleReportDetailViewModel(get()) }
    viewModel { VerificationCodeViewModel(get(), get(), get(), get()) }
    viewModel { UnreadBadgeViewModel(androidContext(), get(), get()) }
    viewModel { vip.mystery0.pixel.text.viewmodel.DiagnosticReportViewModel(get()) }
}
