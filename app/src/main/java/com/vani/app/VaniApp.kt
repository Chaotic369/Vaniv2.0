package com.vani.app
​import android.app.Application
import com.vani.app.audio.OboeMicController
import com.vani.app.cloud.GeminiLiveClient
import com.vani.app.data.AppDataStore
import com.vani.app.data.DeviceStatsProvider
import com.vani.app.data.PrefsStore
import com.vani.app.data.TimerManager
import com.vani.app.data.TodoStore
import com.vani.app.local.FastPaths
import com.vani.app.local.InstantControlsRegistry
import com.vani.app.local.IntentMatcher
import com.vani.app.local.LocalBrain
import com.vani.app.local.SherpaEngine
import com.vani.app.local.SystemActions
import com.vani.app.overlay.BlackoutController
import com.vani.app.overlay.OverlayManager
import com.vani.app.pipeline.HybridPipeline
import com.vani.app.pipeline.PipelineTelemetry
​class VaniApp : Application() {
​lateinit var prefs: PrefsStore
lateinit var appData: AppDataStore
lateinit var todos: TodoStore
lateinit var timers: TimerManager
lateinit var stats: DeviceStatsProvider
lateinit var telemetry: PipelineTelemetry
lateinit var controlsRegistry: InstantControlsRegistry
lateinit var systemActions: SystemActions
lateinit var fastPaths: FastPaths
lateinit var intentMatcher: IntentMatcher
lateinit var sherpa: SherpaEngine
lateinit var localBrain: LocalBrain
lateinit var geminiLive: GeminiLiveClient
lateinit var oboeMic: OboeMicController
lateinit var overlayManager: OverlayManager
lateinit var blackoutController: BlackoutController
lateinit var pipeline: HybridPipeline
​override fun onCreate() {
super.onCreate()
instance = this
​prefs = PrefsStore(this)
appData = AppDataStore(this)
todos = TodoStore(this)
timers = TimerManager(this)
stats = DeviceStatsProvider(this)
telemetry = PipelineTelemetry()
​controlsRegistry = InstantControlsRegistry(this)
systemActions = SystemActions(this)
fastPaths = FastPaths(this, controlsRegistry, systemActions)
intentMatcher = IntentMatcher(this, systemActions)
sherpa = SherpaEngine(this)
localBrain = LocalBrain(sherpa, fastPaths, intentMatcher)
​geminiLive = GeminiLiveClient(this, prefs, telemetry)
oboeMic = OboeMicController()
overlayManager = OverlayManager(this, prefs)
blackoutController = BlackoutController(this, prefs, todos, timers, stats)
​pipeline = HybridPipeline(
context = this,
prefs = prefs,
oboeMic = oboeMic,
localBrain = localBrain,
geminiLive = geminiLive,
telemetry = telemetry,
overlayManager = overlayManager,
blackoutController = blackoutController
)
​sherpa.warmLoadAsync()
if (prefs.warmWss && prefs.hasGeminiKey()) {
geminiLive.prewarm()
}
}
​companion object {
@Volatile
lateinit var instance: VaniApp
private set
}
}
