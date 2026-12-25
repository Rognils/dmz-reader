package se.c64.dmzreader

import android.app.job.JobScheduler
import android.os.Build
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import se.c64.dmzreader.data.db.DownloadState
import se.c64.dmzreader.data.network.LiveArchiveGuard
import se.c64.dmzreader.data.search.SearchIndexSource
import se.c64.dmzreader.offline.DownloadJobService
import se.c64.dmzreader.offline.UidtDownloadScheduler
import java.net.InetAddress
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger

/**
 * Nedladdningsjobbet (UIDT, Android 14 och senare) när arkivet inte svarar och när jobbet startas om
 * (ADR 0026). Arkivet och GitHub ersätts av lokala servrar på enheten.
 */
@RunWith(AndroidJUnit4::class)
class DownloadJobDeviceTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val container get() = appContainer(context)
    private val issueId = "datormagazin-1986-02"
    private val index: ByteArray by lazy { context.assets.open("search_test.db").use { it.readBytes() } }
    private val brokenArchive = MockWebServer()
    private val github = MockWebServer()
    private val brokenRequests = AtomicInteger(0)
    private var restoreIssue: (() -> Unit)? = null
    private var started = false

    @Before
    fun prepare() {
        assumeTrue("UIDT finns från Android 14", Build.VERSION.SDK_INT >= 34)
        started = true
        LocalArchive.start()
        restoreIssue = LocalArchive.useTestPdfFor(context, issueId)
        removeDownloads(context, issueId)
        val loopback = InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))
        brokenArchive.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                // Omslagen räknas inte. De hämtas av biblioteket, inte av kön.
                if (request.path.orEmpty().endsWith(".pdf")) brokenRequests.incrementAndGet()
                return MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST)
            }
        }
        brokenArchive.start(loopback, 0)
        val sha = MessageDigest.getInstance("SHA-256").digest(index).joinToString("") { "%02x".format(it) }
        github.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                if (request.path.orEmpty().endsWith("search-index.json")) {
                    MockResponse().setBody(
                        """{"manifestVersion": 1, "releaseTag": "v1.0.0", "fileName": "search-test.db", "size": ${index.size},
                        "sha256": "$sha", "searchSchemaVersion": "1", "inventoryDatasetVersion": "2026-10-06-006",
                        "normalizerVersion": "2", "privacyFilterVersion": "3", "minAppVersionCode": 9904}""",
                    )
                } else {
                    MockResponse().setHeader("ETag", "\"job-1\"").setBody(Buffer().write(index))
                }
        }
        github.start(loopback, 0)
        SearchIndexSource.testBase = github.url("/Rognils/dmz-reader/releases")
        runBlocking {
            container.searchIndex.remove()
            // Emulatorns nät kan vara debiterat. Wifi-regeln prövas inte här.
            container.downloadPreferences.setWifiOnly(false)
        }
        container.searchIndexDownloads.reset()
    }

    @After
    fun restore() {
        if (!started) return
        context.getSystemService(JobScheduler::class.java).cancel(UidtDownloadScheduler.JOB_ID)
        LocalArchive.stop()
        restoreIssue?.invoke()
        removeDownloads(context, issueId)
        container.searchIndexDownloads.reset()
        runBlocking {
            container.searchIndex.remove()
            container.downloadPreferences.setWifiOnly(true)
        }
        SearchIndexSource.testBase = NO_GITHUB
        brokenArchive.shutdown()
        github.shutdown()
    }

    private fun waitFor(what: String, timeoutMillis: Long = 20_000, condition: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMillis
        while (!condition()) {
            assertTrue("$what hände inte inom $timeoutMillis ms", System.currentTimeMillis() < end)
            Thread.sleep(50)
        }
    }

    private fun downloadState() = runBlocking {
        container.database.issueLocalStateDao().get(issueId)?.downloadState ?: DownloadState.NONE
    }

    private fun queueIssue() = runBlocking { container.offlineRepository.requestDownload(issueId) }

    private fun archiveIsDown() {
        LiveArchiveGuard.replacement = brokenArchive.url("/")
    }

    @Test
    fun anArchiveThatIsDownIsNotAskedInALoopAndTheIndexIsFetched() {
        archiveIsDown()
        queueIssue()
        container.searchIndexDownloads.request()
        waitFor("beställningen") { container.searchIndexDownloads.hasPending() }
        container.downloadScheduler.start()

        waitFor("sökindexets import") { container.searchIndex.index.value != null }
        Thread.sleep(5_000)
        val asked = brokenRequests.get()
        assertTrue("$asked förfrågningar till ett arkiv som är nere", asked in 1..4)
        assertEquals(DownloadState.QUEUED, downloadState())
    }

    @Test
    fun aNewDownloadStartsAtOnceWhenTheJobWaitsForItsNextAttempt() {
        archiveIsDown()
        queueIssue()
        container.downloadScheduler.start()
        waitFor("det första försöket") { brokenRequests.get() > 0 }
        val jobs = context.getSystemService(JobScheduler::class.java)
        waitFor("systemets väntan") { !DownloadJobService.isRunning && jobs.getPendingJob(UidtDownloadScheduler.JOB_ID) != null }

        // Arkivet svarar igen. En vanlig start, som när användaren trycker Ladda ned, väntar inte ut pausen på 30 sekunder.
        LiveArchiveGuard.replacement = null
        LocalArchive.start()
        container.downloadScheduler.start()
        waitFor("nedladdningen", 10_000) { downloadState() == DownloadState.DOWNLOADED }
    }

    @Test
    fun restartsDuringATransferNeverLeaveTheQueueStanding() {
        LocalArchive.pdfBytesPerSecond = 60_000
        queueIssue()
        container.downloadScheduler.start()
        waitFor("förloppet") { (container.offlineRepository.active.value?.progress?.bytesDownloaded ?: 0) > 0 }
        repeat(4) {
            container.downloadScheduler.start(restart = true)
            Thread.sleep(400)
        }
        LocalArchive.pdfBytesPerSecond = 0
        waitFor("nedladdningen", 25_000) { downloadState() == DownloadState.DOWNLOADED }
        assertNotNull(runBlocking { container.offlineRepository.verifiedFile(issueId) })
    }
}
