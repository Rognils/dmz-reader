package se.c64.dmzreader.ui

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import se.c64.dmzreader.data.backup.BackupRepository
import se.c64.dmzreader.data.db.DmzDatabase
import se.c64.dmzreader.data.hq.HqCache
import se.c64.dmzreader.data.offline.LocalStateStore
import se.c64.dmzreader.data.offline.OfflineRepository
import se.c64.dmzreader.data.pdf.PdfCache
import se.c64.dmzreader.data.pdf.PdfDownloader
import se.c64.dmzreader.data.pdf.PdfFiles
import se.c64.dmzreader.data.pdf.PdfRepository
import se.c64.dmzreader.data.repository.LibraryRepository
import se.c64.dmzreader.data.settings.BackupPreferences
import se.c64.dmzreader.data.settings.DownloadPreferences
import se.c64.dmzreader.offline.DownloadScheduler
import se.c64.dmzreader.testing.inMemoryDatabase
import se.c64.dmzreader.ui.settings.SettingsViewModel
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors

/** "Ladda ned endast via wifi" gäller PDF-kön och sökindexet. Ett väntande jobb startas om när regeln ändras. */
@OptIn(ExperimentalCoroutinesApi::class)
class SettingsWifiRuleTest {
    @get:Rule val folder = TemporaryFolder()
    private val main = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private lateinit var db: DmzDatabase

    private val preferences = object : DownloadPreferences {
        val wifiOnly = MutableStateFlow(true)
        override fun observeWifiOnly(): Flow<Boolean> = wifiOnly
        override suspend fun setWifiOnly(value: Boolean) { wifiOnly.value = value }
        override suspend fun notificationQuestionShown() = true
        override suspend fun setNotificationQuestionShown() = Unit
    }

    /** Regeln som gällde vid varje omstart av nedladdningarna. */
    private val restarts = CopyOnWriteArrayList<Boolean>()

    @Before
    fun setUp() {
        Dispatchers.setMain(main)
        db = inMemoryDatabase()
    }

    @After
    fun tearDown() {
        db.close()
        Dispatchers.resetMain()
        main.close()
    }

    private fun changeRule(pendingIndex: Boolean) = runBlocking {
        val cache = PdfCache(folder.newFolder())
        val files = PdfFiles(folder.newFolder())
        val localState = LocalStateStore(db.issueLocalStateDao())
        val client = PdfDownloader.createHttpClient()
        val offline = OfflineRepository(db.issueDao(), localState, files, cache, PdfDownloader(client, files))
        offline.reconcile()
        val viewModel = SettingsViewModel(
            offlineRepository = offline,
            pdfRepository = PdfRepository(cache, PdfDownloader(client, cache), localState, log = {}),
            libraryRepository = LibraryRepository(db.issueDao(), db.issueUserStateDao(), db.issueLocalStateDao()),
            downloadPreferences = preferences,
            downloadScheduler = object : DownloadScheduler {
                override val runsInBackground = true
                override fun start(restart: Boolean) { if (restart) restarts += preferences.wifiOnly.value }
            },
            thumbnailRoot = folder.newFolder(),
            hqCache = HqCache(folder.newFolder()),
            backupRepository = BackupRepository(db.issueUserStateDao(), db.bookmarkDao(), db.readingSessionDao(), db.backupDao(), "test"),
            backupPreferences = object : BackupPreferences {
                override fun observeLastExport(): Flow<Long?> = flowOf(null)
                override suspend fun setLastExport(timeMillis: Long) = Unit
            },
            readDocument = { "" },
            writeDocument = { _, _ -> },
            hasPendingIndex = { pendingIndex },
        )
        try {
            viewModel.setWifiOnly(false)
            withTimeout(10_000) { while (preferences.wifiOnly.value) delay(10) }
            delay(500)
        } finally {
            viewModel.viewModelScope.cancel()
        }
    }

    @Test
    fun `a waiting search index is restarted with the new rule, also with an empty queue`() {
        changeRule(pendingIndex = true)
        assertEquals(listOf(false), restarts.toList())
    }

    @Test
    fun `nothing is started when nothing waits`() {
        changeRule(pendingIndex = false)
        assertEquals(emptyList<Boolean>(), restarts.toList())
    }
}
