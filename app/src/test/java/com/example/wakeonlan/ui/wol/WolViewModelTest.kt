package com.example.wakeonlan.ui.wol

import com.example.wakeonlan.data.ActivityLogRepository
import com.example.wakeonlan.data.TargetRepository
import com.example.wakeonlan.domain.ActivityLogEntry
import com.example.wakeonlan.domain.ActivityLogEvent
import com.example.wakeonlan.domain.BootVerificationConfig
import com.example.wakeonlan.domain.SavedTarget
import com.example.wakeonlan.domain.ServerProbeStatus
import com.example.wakeonlan.domain.TargetLogAction
import com.example.wakeonlan.domain.TargetStore
import com.example.wakeonlan.domain.WakeError
import com.example.wakeonlan.domain.WakeStatus
import com.example.wakeonlan.domain.WolFailure
import com.example.wakeonlan.domain.WolTarget
import com.example.wakeonlan.network.ServerProbeRepository
import com.example.wakeonlan.network.WolRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalTime
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class WolViewModelTest {
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `init loads saved store and selected target`() = runTest(testDispatcher) {
        val secondary = SavedTarget(
            id = "nas-1",
            target = WolTarget(
                name = "NAS",
                macAddress = "AA:BB:CC:DD:EE:FF",
                broadcastIp = "10.0.0.255",
                port = 7,
            ),
            bootConfig = BootVerificationConfig(
                serverIp = "10.0.0.50",
                probePort = 2283,
                timeoutSeconds = 90,
            ),
        )
        val prefs = FakeTargetRepository(
            initialStore = TargetStore(
                targets = listOf(SAMPLE_TARGET, secondary),
                selectedTargetId = "nas-1",
            ),
        )
        val viewModel = WolViewModel(
            prefsRepo = prefs,
            wolRepo = FakeWolRepository(),
            probeRepo = FakeServerProbeRepository(),
        )
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(2, state.targets.size)
        assertEquals("nas-1", state.selectedTargetId)
        assertEquals("NAS", state.selectedTarget?.target?.name)
        assertEquals(2283, state.selectedTarget?.bootConfig?.probePort)
    }

    @Test
    fun `add target form validates fields and saves new target as selected`() = runTest(testDispatcher) {
        val prefs = FakeTargetRepository()
        var generatedIndex = 0
        val viewModel = WolViewModel(
            prefsRepo = prefs,
            wolRepo = FakeWolRepository(),
            probeRepo = FakeServerProbeRepository(),
            idProvider = { "target-${++generatedIndex}" },
        )
        runCurrent()

        viewModel.openAddTarget()
        val initialEditor = viewModel.uiState.value.editorState
        assertNotNull(initialEditor)
        assertFalse(initialEditor!!.isFormValid)
        assertFalse(initialEditor.showMacError)

        viewModel.onEditorNameChanged("  Media Box  ")
        viewModel.onEditorMacChanged("aa-bb-cc-dd-ee-ff")
        viewModel.onEditorIpChanged("192.168.10.255")
        viewModel.onEditorServerIpChanged("192.168.10.100")
        viewModel.onEditorProbePortChanged("2283")
        viewModel.onEditorTimeoutSecondsChanged("90")

        assertTrue(viewModel.uiState.value.editorState!!.isFormValid)

        viewModel.saveTarget()
        runCurrent()

        val state = viewModel.uiState.value
        assertNull(state.editorState)
        assertEquals(2, state.targets.size)
        assertEquals("target-1", state.selectedTargetId)
        assertEquals("Media Box", state.selectedTarget?.target?.name)
        assertEquals("AA:BB:CC:DD:EE:FF", state.selectedTarget?.target?.macAddress)
        assertEquals("192.168.10.255", state.selectedTarget?.target?.broadcastIp)
        assertEquals(WolTarget.DEFAULT_PORT, state.selectedTarget?.target?.port)
        assertEquals(
            BootVerificationConfig("192.168.10.100", 2283, 90),
            state.selectedTarget?.bootConfig,
        )
        assertEquals(state.targets, prefs.savedStore.targets)
    }

    @Test
    fun `edit target preserves backend udp port and updates card configuration`() = runTest(testDispatcher) {
        val customPortTarget = SavedTarget(
            id = "custom-1",
            target = WolTarget(
                name = "Lab Box",
                macAddress = "11:22:33:44:55:66",
                broadcastIp = "10.0.0.255",
                port = 7,
            ),
            bootConfig = BootVerificationConfig("10.0.0.10", 22, 60),
        )
        val prefs = FakeTargetRepository(
            initialStore = TargetStore(
                targets = listOf(customPortTarget),
                selectedTargetId = "custom-1",
            ),
        )
        val viewModel = WolViewModel(prefs, FakeWolRepository(), FakeServerProbeRepository())
        runCurrent()

        viewModel.openEditTarget("custom-1")
        viewModel.onEditorNameChanged("Lab Box Updated")
        viewModel.onEditorProbePortChanged("443")
        viewModel.saveTarget()
        runCurrent()

        val updated = viewModel.uiState.value.selectedTarget!!
        assertEquals("Lab Box Updated", updated.target.name)
        assertEquals(7, updated.target.port)
        assertEquals(443, updated.bootConfig.probePort)
    }

    @Test
    fun `openAddTarget leaves MAC empty and pre-fills broadcast IP while preserving boot verification defaults`() =
        runTest(testDispatcher) {
            val viewModel = WolViewModel(
                prefsRepo = FakeTargetRepository(initialStore = TargetStore()),
                wolRepo = FakeWolRepository(),
                probeRepo = FakeServerProbeRepository(),
            )
            runCurrent()

            assertTrue(viewModel.uiState.value.targets.isEmpty())

            viewModel.openAddTarget()
            val editor = viewModel.uiState.value.editorState!!
            assertEquals("", editor.nameInput)
            assertEquals("", editor.macInput)
            assertEquals(WolTarget.DEFAULT_BROADCAST_IP, editor.ipInput)
            assertEquals("", editor.serverIpInput)
            assertEquals(BootVerificationConfig.DEFAULT_PROBE_PORT.toString(), editor.probePortInput)
            assertEquals(BootVerificationConfig.DEFAULT_TIMEOUT_SECONDS.toString(), editor.timeoutSecondsInput)
            assertFalse(editor.isFormValid)
        }

    @Test
    fun `saveTarget refuses duplicate MAC on add and clears error when MAC changes`() =
        runTest(testDispatcher) {
            val prefs = FakeTargetRepository()
            val viewModel = WolViewModel(prefs, FakeWolRepository(), FakeServerProbeRepository())
            runCurrent()

            viewModel.openAddTarget()
            viewModel.onEditorNameChanged("Duplicate Server")
            viewModel.onEditorMacChanged(TEST_MAC.lowercase().replace(":", "-"))
            viewModel.onEditorIpChanged(TEST_BROADCAST_IP)
            viewModel.onEditorServerIpChanged("192.168.1.100")
            viewModel.saveTarget()
            runCurrent()

            val rejectedEditor = viewModel.uiState.value.editorState
            assertNotNull(rejectedEditor)
            assertTrue(rejectedEditor!!.isDuplicateError)
            assertEquals(1, viewModel.uiState.value.targets.size)

            viewModel.onEditorMacChanged("AA:BB:CC:DD:EE:01")
            assertFalse(viewModel.uiState.value.editorState!!.isDuplicateError)

            viewModel.saveTarget()
            runCurrent()

            assertNull(viewModel.uiState.value.editorState)
            assertEquals(2, viewModel.uiState.value.targets.size)
        }

    @Test
    fun `onEditorMacChanged formats pasted unformatted and hyphenated MACs and clears duplicate error`() =
        runTest(testDispatcher) {
            val prefs = FakeTargetRepository()
            val viewModel = WolViewModel(prefs, FakeWolRepository(), FakeServerProbeRepository())
            runCurrent()

            viewModel.openAddTarget()
            viewModel.onEditorNameChanged("Workstation")
            // Trigger duplicate error first
            viewModel.onEditorMacChanged(TEST_MAC)
            viewModel.onEditorIpChanged(TEST_BROADCAST_IP)
            viewModel.onEditorServerIpChanged("192.168.10.200")
            viewModel.saveTarget()
            runCurrent()
            assertTrue(viewModel.uiState.value.editorState!!.isDuplicateError)

            // Pasting raw hex MAC formats it, validates it, and clears duplicate error
            viewModel.onEditorMacChanged("aabbccddeeff")
            val editorAfterRaw = viewModel.uiState.value.editorState!!
            assertEquals("AA:BB:CC:DD:EE:FF", editorAfterRaw.macInput)
            assertFalse(editorAfterRaw.isMacInvalid)
            assertFalse(editorAfterRaw.isDuplicateError)

            // Pasting dot-separated Cisco-style MAC also normalizes cleanly
            viewModel.onEditorMacChanged("1122.3344.5566")
            val editorAfterDots = viewModel.uiState.value.editorState!!
            assertEquals("11:22:33:44:55:66", editorAfterDots.macInput)
            assertFalse(editorAfterDots.isMacInvalid)
        }

    @Test
    fun `saveTarget refuses editing target MAC to match another existing target`() =
        runTest(testDispatcher) {
            val second = SavedTarget(
                id = "second",
                target = WolTarget(
                    name = "NAS",
                    macAddress = "11:22:33:44:55:66",
                    broadcastIp = TEST_BROADCAST_IP,
                ),
            )
            val prefs = FakeTargetRepository(
                initialStore = TargetStore(
                    targets = listOf(SAMPLE_TARGET, second),
                    selectedTargetId = "second",
                ),
            )
            val viewModel = WolViewModel(prefs, FakeWolRepository(), FakeServerProbeRepository())
            runCurrent()

            viewModel.openEditTarget("second")
            viewModel.onEditorMacChanged(TEST_MAC)
            viewModel.saveTarget()
            runCurrent()

            assertNotNull(viewModel.uiState.value.editorState)
            assertTrue(viewModel.uiState.value.editorState!!.isDuplicateError)
            assertEquals("11:22:33:44:55:66", viewModel.uiState.value.targets[1].target.macAddress)
        }

    @Test
    fun `requestCloseEditor closes immediately when no changes were made`() = runTest(testDispatcher) {
        val viewModel = WolViewModel(FakeTargetRepository(), FakeWolRepository(), FakeServerProbeRepository())
        runCurrent()

        viewModel.openEditTarget(SavedTarget.DEFAULT_ID)
        assertNotNull(viewModel.uiState.value.editorState)
        assertFalse(viewModel.uiState.value.editorState!!.hasUnsavedChanges)

        viewModel.requestCloseEditor()
        assertNull(viewModel.uiState.value.editorState)
    }

    @Test
    fun `requestCloseEditor shows discard dialog on unsaved changes and Cancel keeps edits while Discard closes`() =
        runTest(testDispatcher) {
            val viewModel = WolViewModel(FakeTargetRepository(), FakeWolRepository(), FakeServerProbeRepository())
            runCurrent()

            viewModel.openEditTarget(SavedTarget.DEFAULT_ID)
            viewModel.onEditorNameChanged("Modified Server")
            assertTrue(viewModel.uiState.value.editorState!!.hasUnsavedChanges)

            viewModel.requestCloseEditor()
            val withDialog = viewModel.uiState.value.editorState
            assertNotNull(withDialog)
            assertTrue(withDialog!!.showDiscardDialog)

            viewModel.dismissDiscardDialog()
            val afterCancel = viewModel.uiState.value.editorState
            assertNotNull(afterCancel)
            assertFalse(afterCancel!!.showDiscardDialog)
            assertEquals("Modified Server", afterCancel.nameInput)

            viewModel.requestCloseEditor()
            assertTrue(viewModel.uiState.value.editorState!!.showDiscardDialog)

            viewModel.discardEditorChanges()
            assertNull(viewModel.uiState.value.editorState)
            assertEquals(SAMPLE_TARGET.target.name, viewModel.uiState.value.selectedTarget?.target?.name)
        }

    @Test
    fun `reverting edited field back to original value clears hasUnsavedChanges`() = runTest(testDispatcher) {
        val viewModel = WolViewModel(FakeTargetRepository(), FakeWolRepository(), FakeServerProbeRepository())
        runCurrent()

        viewModel.openEditTarget(SavedTarget.DEFAULT_ID)
        viewModel.onEditorNameChanged("Temp Name")
        assertTrue(viewModel.uiState.value.editorState!!.hasUnsavedChanges)

        viewModel.onEditorNameChanged(SAMPLE_TARGET.target.name)
        assertFalse(viewModel.uiState.value.editorState!!.hasUnsavedChanges)

        viewModel.requestCloseEditor()
        assertNull(viewModel.uiState.value.editorState)
    }

    @Test
    fun `edit target moves edited target to top of list and persists new order`() =
        runTest(testDispatcher) {
            val first = SavedTarget(
                id = "first",
                target = WolTarget(
                    name = "First",
                    macAddress = "00:11:22:33:44:55",
                    broadcastIp = TEST_BROADCAST_IP,
                ),
            )
            val second = SavedTarget(
                id = "second",
                target = WolTarget(
                    name = "Second",
                    macAddress = "AA:BB:CC:DD:EE:FF",
                    broadcastIp = TEST_BROADCAST_IP,
                ),
            )
            val prefs = FakeTargetRepository(
                initialStore = TargetStore(
                    targets = listOf(first, second),
                    selectedTargetId = "first",
                ),
            )
            val probe = FakeServerProbeRepository()
            val viewModel = WolViewModel(prefs, FakeWolRepository(), probe)
            runCurrent()

            viewModel.selectTarget("second")
            viewModel.openEditTarget("second")
            viewModel.onEditorNameChanged("Second Updated")
            viewModel.saveTarget()
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(listOf("second", "first"), state.targets.map { it.id })
            assertEquals("Second Updated", state.targets.first().target.name)
            assertEquals("second", state.selectedTargetId)
            assertEquals(listOf("second", "first"), prefs.savedStore.targets.map { it.id })
            assertEquals(0, probe.attempts)
        }

    @Test
    fun `wakeServer moves started target to top and polls every 3s until Online then stops`() =
        runTest(testDispatcher) {
            val secondTarget = SavedTarget(
                id = "immich-1",
                target = WolTarget(
                    name = "Immich Server",
                    macAddress = "AA:BB:CC:DD:EE:FF",
                    broadcastIp = "192.168.10.255",
                ),
                bootConfig = BootVerificationConfig("192.168.10.100", 2283, 90),
            )
            val prefs = FakeTargetRepository(
                initialStore = TargetStore(
                    targets = listOf(SAMPLE_TARGET, secondTarget),
                    selectedTargetId = SavedTarget.DEFAULT_ID,
                ),
            )
            val wol = FakeWolRepository()
            val probe = FakeServerProbeRepository(succeedOnAttempt = 3)
            val viewModel = WolViewModel(
                prefsRepo = prefs,
                wolRepo = wol,
                probeRepo = probe,
                nowProvider = { LocalTime.of(9, 5, 3) },
            )
            runCurrent()

            viewModel.selectTarget("immich-1")
            runCurrent()
            // Selecting a target must never trigger health checks
            assertEquals(0, probe.attempts)

            viewModel.wakeServer()
            runCurrent()

            assertEquals(secondTarget.target, wol.lastSentTarget)
            assertEquals(listOf("immich-1", SavedTarget.DEFAULT_ID), viewModel.uiState.value.targets.map { it.id })
            assertEquals(listOf("immich-1", SavedTarget.DEFAULT_ID), prefs.savedStore.targets.map { it.id })
            assertEquals(
                WakeStatus.Success("AA:BB:CC:DD:EE:FF", "09:05:03", "Immich Server"),
                viewModel.uiState.value.status,
            )
            assertEquals(1, probe.attempts)
            assertEquals(
                ServerProbeStatus.Probing("192.168.10.100", 2283),
                viewModel.uiState.value.probeStatusFor("immich-1"),
            )
            assertEquals(
                ServerProbeStatus.Idle,
                viewModel.uiState.value.probeStatusFor(SavedTarget.DEFAULT_ID),
            )

            // Attempt 2 at +3s
            advanceTimeBy(3.seconds)
            runCurrent()
            assertEquals(2, probe.attempts)
            assertEquals(
                ServerProbeStatus.Probing("192.168.10.100", 2283),
                viewModel.uiState.value.probeStatusFor("immich-1"),
            )

            // Attempt 3 at +6s succeeds
            advanceTimeBy(3.seconds)
            runCurrent()
            assertEquals(3, probe.attempts)
            assertEquals(
                ServerProbeStatus.Online("192.168.10.100", 2283),
                viewModel.uiState.value.probeStatusFor("immich-1"),
            )
            assertEquals(
                WakeStatus.ServerOnline("192.168.10.100", 2283, "Immich Server"),
                viewModel.uiState.value.status,
            )

            // No further probes occur after Online even over a long period
            advanceTimeBy(120.seconds)
            runCurrent()
            assertEquals(3, probe.attempts)
            assertEquals(WakeStatus.Idle, viewModel.uiState.value.status)
            assertEquals(
                ServerProbeStatus.Online("192.168.10.100", 2283),
                viewModel.uiState.value.probeStatusFor("immich-1"),
            )
        }

    @Test
    fun `wakeServer polls every 3s only within timeout and stops on TimedOut`() =
        runTest(testDispatcher) {
            val prefs = FakeTargetRepository()
            val wol = FakeWolRepository()
            val probe = FakeServerProbeRepository(succeedOnAttempt = Int.MAX_VALUE)
            val viewModel = WolViewModel(
                prefsRepo = prefs,
                wolRepo = wol,
                probeRepo = probe,
                nowProvider = { LocalTime.of(9, 5, 3) },
                elapsedMsProvider = { testScheduler.currentTime },
            )
            runCurrent()

            viewModel.wakeServer()
            runCurrent()
            assertEquals(1, probe.attempts)

            advanceTimeBy(59.seconds)
            runCurrent()
            assertEquals(
                ServerProbeStatus.Probing(
                    BootVerificationConfig.DEFAULT_SERVER_IP,
                    BootVerificationConfig.DEFAULT_PROBE_PORT,
                ),
                viewModel.uiState.value.probeStatusFor(SavedTarget.DEFAULT_ID),
            )
            assertEquals(20, probe.attempts)

            advanceTimeBy(1.seconds)
            runCurrent()
            assertEquals(
                ServerProbeStatus.TimedOut(
                    BootVerificationConfig.DEFAULT_SERVER_IP,
                    BootVerificationConfig.DEFAULT_PROBE_PORT,
                ),
                viewModel.uiState.value.probeStatusFor(SavedTarget.DEFAULT_ID),
            )

            val attemptsAtTimeout = probe.attempts
            // No more probes happen outside the timeout window unless Wake Server is pressed again
            advanceTimeBy(120.seconds)
            runCurrent()
            assertEquals(attemptsAtTimeout, probe.attempts)

            // Pressing Wake Server again initiates a new verification window
            viewModel.wakeServer()
            runCurrent()
            assertEquals(attemptsAtTimeout + 1, probe.attempts)
        }

    @Test
    fun `wakeServer ignores repeated taps within the cooldown window`() =
        runTest(testDispatcher) {
            val wol = FakeWolRepository()
            val viewModel = WolViewModel(
                prefsRepo = FakeTargetRepository(),
                wolRepo = wol,
                probeRepo = FakeServerProbeRepository(succeedOnAttempt = Int.MAX_VALUE),
                nowProvider = { LocalTime.of(9, 5, 3) },
                elapsedMsProvider = { testScheduler.currentTime },
            )
            runCurrent()

            viewModel.wakeServer()
            runCurrent()
            assertEquals(1, wol.sendCount)

            // Rapid repeated taps must not send additional Magic Packets
            repeat(5) {
                viewModel.wakeServer()
                runCurrent()
            }
            advanceTimeBy(1.seconds)
            runCurrent()
            viewModel.wakeServer()
            runCurrent()
            assertEquals(1, wol.sendCount)

            // Once the cooldown has elapsed, a new tap sends again
            advanceTimeBy(WolViewModel.MIN_WAKE_INTERVAL)
            runCurrent()
            viewModel.wakeServer()
            runCurrent()
            assertEquals(2, wol.sendCount)
        }

    @Test
    fun `wakeServer wakes and probes only the selected target when another target is online`() =
        runTest(testDispatcher) {
            val onlineServer = SavedTarget(
                id = "real-server",
                target = WolTarget(
                    name = "Real Server",
                    macAddress = TEST_MAC,
                    broadcastIp = TEST_BROADCAST_IP,
                ),
                bootConfig = BootVerificationConfig("192.168.1.100", 22, 60),
            )
            val testFakeTarget = SavedTarget(
                id = "fake-target",
                target = WolTarget(
                    name = "Fake Test Target",
                    macAddress = "DE:AD:BE:EF:00:01",
                    broadcastIp = TEST_BROADCAST_IP,
                ),
                bootConfig = BootVerificationConfig("192.168.1.222", 22, 60),
            )
            val prefs = FakeTargetRepository(
                initialStore = TargetStore(
                    targets = listOf(onlineServer, testFakeTarget),
                    selectedTargetId = "real-server",
                ),
            )
            val wol = FakeWolRepository()
            val probe = EndpointAwareProbeRepository(
                onlineEndpoints = setOf("192.168.1.100" to 22),
            )
            val viewModel = WolViewModel(
                prefsRepo = prefs,
                wolRepo = wol,
                probeRepo = probe,
                nowProvider = { LocalTime.of(13, 15, 0) },
                elapsedMsProvider = { testScheduler.currentTime },
            )
            runCurrent()

            // Wake real server -> immediately Online
            viewModel.wakeServer()
            runCurrent()
            assertEquals(
                ServerProbeStatus.Online("192.168.1.100", 22),
                viewModel.uiState.value.probeStatusFor("real-server"),
            )
            assertEquals(
                WakeStatus.ServerOnline("192.168.1.100", 22, "Real Server"),
                viewModel.uiState.value.status,
            )

            // Immediately select the second target (even within 2s of waking the first target)
            viewModel.selectTarget("fake-target")
            runCurrent()
            // Switching targets must clear the previous target's status banner
            assertEquals(WakeStatus.Idle, viewModel.uiState.value.status)

            // Wake the second target immediately -> must NOT be blocked by first target's cooldown
            // and must NOT confuse endpoints or status with the first target
            viewModel.wakeServer()
            runCurrent()
            assertEquals(testFakeTarget.target, wol.lastSentTarget)
            assertEquals(2, wol.sendCount)
            assertEquals(
                ServerProbeStatus.Probing("192.168.1.222", 22),
                viewModel.uiState.value.probeStatusFor("fake-target"),
            )
            assertEquals(
                ServerProbeStatus.Online("192.168.1.100", 22),
                viewModel.uiState.value.probeStatusFor("real-server"),
            )
            assertEquals(
                WakeStatus.Success("DE:AD:BE:EF:00:01", "13:15:00", "Fake Test Target"),
                viewModel.uiState.value.status,
            )
            assertEquals("192.168.1.222" to 22, probe.lastProbedEndpoint)
        }

    @Test
    fun `wakeServer cancels prior target active probe so only selected target is verified`() =
        runTest(testDispatcher) {
            val first = SavedTarget(
                id = "t1",
                target = WolTarget(
                    name = "Server One",
                    macAddress = "00:11:22:33:44:55",
                    broadcastIp = TEST_BROADCAST_IP,
                ),
                bootConfig = BootVerificationConfig("192.168.1.10", 22, 60),
            )
            val second = SavedTarget(
                id = "t2",
                target = WolTarget(
                    name = "Server Two",
                    macAddress = "AA:BB:CC:DD:EE:FF",
                    broadcastIp = TEST_BROADCAST_IP,
                ),
                bootConfig = BootVerificationConfig("192.168.1.20", 2283, 60),
            )
            val prefs = FakeTargetRepository(
                initialStore = TargetStore(listOf(first, second), selectedTargetId = "t1"),
            )
            val probe = EndpointAwareProbeRepository(
                onlineEndpoints = setOf("192.168.1.10" to 22),
                succeedAfterAttempt = 2,
            )
            val viewModel = WolViewModel(
                prefsRepo = prefs,
                wolRepo = FakeWolRepository(),
                probeRepo = probe,
                nowProvider = { LocalTime.of(13, 15, 0) },
                elapsedMsProvider = { testScheduler.currentTime },
            )
            runCurrent()

            // Start waking Server One (currently Probing)
            viewModel.wakeServer()
            runCurrent()
            assertTrue(viewModel.uiState.value.probeStatusFor("t1") is ServerProbeStatus.Probing)

            // Switch to Server Two and click Wake Server
            viewModel.selectTarget("t2")
            viewModel.wakeServer()
            runCurrent()

            // Server One's unfinished probe must be cancelled & cleared back to Idle
            assertEquals(ServerProbeStatus.Idle, viewModel.uiState.value.probeStatusFor("t1"))
            assertEquals(
                ServerProbeStatus.Probing("192.168.1.20", 2283),
                viewModel.uiState.value.probeStatusFor("t2"),
            )

            // Advance time: only Server Two is probed (Server One must never flip to Online)
            advanceTimeBy(6.seconds)
            runCurrent()
            assertEquals(ServerProbeStatus.Idle, viewModel.uiState.value.probeStatusFor("t1"))
            assertTrue(probe.probedEndpoints.drop(1).all { it == ("192.168.1.20" to 2283) })
        }

    @Test
    fun `editor flags shared probe endpoint warning when server IP and port match another target`() =
        runTest(testDispatcher) {
            val viewModel = WolViewModel(
                prefsRepo = FakeTargetRepository(),
                wolRepo = FakeWolRepository(),
                probeRepo = FakeServerProbeRepository(),
            )
            runCurrent()

            viewModel.openAddTarget()
            viewModel.onEditorMacChanged("AA:BB:CC:DD:EE:FF")
            viewModel.onEditorServerIpChanged(BootVerificationConfig.DEFAULT_SERVER_IP)
            assertTrue(viewModel.uiState.value.editorState!!.hasSharedProbeEndpointWarning)

            // Changing to a distinct IP clears the warning
            viewModel.onEditorServerIpChanged("192.168.1.200")
            assertFalse(viewModel.uiState.value.editorState!!.hasSharedProbeEndpointWarning)
        }

    @Test
    fun `enterSleepMode cancels active probe and resets transient status`() = runTest(testDispatcher) {
        val prefs = FakeTargetRepository()
        val wol = FakeWolRepository()
        val probe = FakeServerProbeRepository(succeedOnAttempt = Int.MAX_VALUE)
        val viewModel = WolViewModel(prefs, wol, probe)
        runCurrent()

        viewModel.wakeServer()
        runCurrent()

        assertTrue(viewModel.uiState.value.probeStatusFor(SavedTarget.DEFAULT_ID) is ServerProbeStatus.Probing)
        assertTrue(viewModel.uiState.value.status is WakeStatus.Success)
        val attemptsBeforeSleep = probe.attempts

        viewModel.enterSleepMode()

        assertEquals(WakeStatus.Idle, viewModel.uiState.value.status)
        assertEquals(
            ServerProbeStatus.Idle,
            viewModel.uiState.value.probeStatusFor(SavedTarget.DEFAULT_ID),
        )

        advanceTimeBy(30.seconds)
        runCurrent()
        assertEquals(attemptsBeforeSleep, probe.attempts)
    }

    @Test
    fun `wakeServer maps WolFailure NoNetwork to WakeError NO_NETWORK and clears after 10s`() =
        runTest(testDispatcher) {
            val prefs = FakeTargetRepository()
            val wol = FakeWolRepository(
                nextResult = Result.failure(WolFailure.NoNetwork("No network")),
            )
            val probe = FakeServerProbeRepository()
            val viewModel = WolViewModel(prefs, wol, probe)
            runCurrent()

            viewModel.wakeServer()
            runCurrent()

            assertEquals(WakeStatus.Error(WakeError.NO_NETWORK), viewModel.uiState.value.status)
            assertEquals(
                ServerProbeStatus.Idle,
                viewModel.uiState.value.probeStatusFor(SavedTarget.DEFAULT_ID),
            )
            assertEquals(0, probe.attempts)

            advanceTimeBy(WolViewModel.ACKNOWLEDGEMENT_DURATION - 1.milliseconds)
            runCurrent()
            assertEquals(WakeStatus.Error(WakeError.NO_NETWORK), viewModel.uiState.value.status)

            advanceTimeBy(1.milliseconds)
            runCurrent()
            assertEquals(WakeStatus.Idle, viewModel.uiState.value.status)
        }

    @Test
    fun `deleteTarget removes target and falls back to remaining selection`() = runTest(testDispatcher) {
        val second = SavedTarget(
            id = "second",
            target = WolTarget(
                name = "Backup NAS",
                macAddress = "AA:BB:CC:DD:EE:FF",
                broadcastIp = TEST_BROADCAST_IP,
            ),
        )
        val prefs = FakeTargetRepository(
            initialStore = TargetStore(
                targets = listOf(SAMPLE_TARGET, second),
                selectedTargetId = "second",
            ),
        )
        val viewModel = WolViewModel(prefs, FakeWolRepository(), FakeServerProbeRepository())
        runCurrent()

        viewModel.deleteTarget("second")
        runCurrent()

        val state = viewModel.uiState.value
        assertEquals(1, state.targets.size)
        assertEquals(SavedTarget.DEFAULT_ID, state.selectedTargetId)
    }

    @Test
    fun `deleteTarget removes last remaining target cleanly`() = runTest(testDispatcher) {
        val prefs = FakeTargetRepository()
        val viewModel = WolViewModel(prefs, FakeWolRepository(), FakeServerProbeRepository())
        runCurrent()

        viewModel.deleteTarget(SavedTarget.DEFAULT_ID)
        runCurrent()

        val state = viewModel.uiState.value
        assertTrue(state.targets.isEmpty())
        assertNull(state.selectedTarget)
        assertEquals("", state.selectedTargetId)
        assertTrue(prefs.savedStore.targets.isEmpty())
    }

    @Test
    fun `delete confirmation dialog flow supports cancel and confirm`() = runTest(testDispatcher) {
        val prefs = FakeTargetRepository()
        val viewModel = WolViewModel(prefs, FakeWolRepository(), FakeServerProbeRepository())
        runCurrent()

        viewModel.requestDeleteConfirmation(SavedTarget.DEFAULT_ID)
        assertEquals(SavedTarget.DEFAULT_ID, viewModel.uiState.value.pendingDeleteTargetId)
        assertEquals(SavedTarget.DEFAULT_ID, viewModel.uiState.value.pendingDeleteTarget?.id)

        viewModel.dismissDeleteConfirmation()
        assertNull(viewModel.uiState.value.pendingDeleteTargetId)
        assertEquals(1, viewModel.uiState.value.targets.size)

        viewModel.requestDeleteConfirmation(SavedTarget.DEFAULT_ID)
        viewModel.confirmDeleteTarget()
        runCurrent()

        assertNull(viewModel.uiState.value.pendingDeleteTargetId)
        assertTrue(viewModel.uiState.value.targets.isEmpty())
    }

    @Test
    fun `editor delete confirmation supports cancel and confirm`() = runTest(testDispatcher) {
        val prefs = FakeTargetRepository()
        val viewModel = WolViewModel(prefs, FakeWolRepository(), FakeServerProbeRepository())
        runCurrent()

        viewModel.openEditTarget(SavedTarget.DEFAULT_ID)
        viewModel.requestEditorDeleteConfirmation()
        assertTrue(viewModel.uiState.value.editorState!!.showDeleteDialog)

        viewModel.dismissEditorDeleteDialog()
        assertFalse(viewModel.uiState.value.editorState!!.showDeleteDialog)
        assertEquals(1, viewModel.uiState.value.targets.size)

        viewModel.requestEditorDeleteConfirmation()
        viewModel.confirmEditorDelete()
        runCurrent()

        assertNull(viewModel.uiState.value.editorState)
        assertTrue(viewModel.uiState.value.targets.isEmpty())
    }

    @Test
    fun `resetDefaults clears store to empty targets and clears probe statuses`() = runTest(testDispatcher) {
        val prefs = FakeTargetRepository(
            initialStore = TargetStore(
                targets = listOf(
                    SavedTarget(
                        id = "custom",
                        target = WolTarget(
                            name = "Custom",
                            macAddress = TEST_MAC,
                            broadcastIp = TEST_BROADCAST_IP,
                        ),
                    ),
                ),
                selectedTargetId = "custom",
            ),
        )
        val viewModel = WolViewModel(prefs, FakeWolRepository(), FakeServerProbeRepository())
        advanceUntilIdle()

        viewModel.resetDefaults()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.targets.isEmpty())
        assertEquals("", state.selectedTargetId)
        assertNull(state.selectedTarget)
        assertTrue(state.probeStatuses.isEmpty())
    }

    @Test
    fun `moveTarget and finishTargetReorder reorder devices, persist store, and record log`() =
        runTest(testDispatcher) {
            val first = SavedTarget(
                id = "t1",
                target = WolTarget(name = "One", macAddress = "00:11:22:33:44:55", broadcastIp = TEST_BROADCAST_IP),
            )
            val second = SavedTarget(
                id = "t2",
                target = WolTarget(name = "Two", macAddress = "AA:BB:CC:DD:EE:FF", broadcastIp = TEST_BROADCAST_IP),
            )
            val third = SavedTarget(
                id = "t3",
                target = WolTarget(name = "Three", macAddress = "11:22:33:44:55:66", broadcastIp = TEST_BROADCAST_IP),
            )
            val prefs = FakeTargetRepository(
                initialStore = TargetStore(
                    targets = listOf(first, second, third),
                    selectedTargetId = "t1",
                ),
            )
            val viewModel = WolViewModel(prefs, FakeWolRepository(), FakeServerProbeRepository())
            runCurrent()

            viewModel.moveTarget(fromIndex = 2, toIndex = 0)
            viewModel.finishTargetReorder(movedTargetId = "t3", didReorder = true)
            runCurrent()

            assertEquals(listOf("t3", "t1", "t2"), viewModel.uiState.value.targets.map { it.id })
            assertEquals(listOf("t3", "t1", "t2"), prefs.savedStore.targets.map { it.id })

            val lastLog = viewModel.uiState.value.logs.lastOrNull()
            assertNotNull(lastLog)
            val reorderedEvent = lastLog!!.event as ActivityLogEvent.TargetUpdated
            assertEquals("Three", reorderedEvent.targetName)
            assertEquals(TargetLogAction.REORDERED, reorderedEvent.action)
        }

    @Test
    fun `wake lifecycle logs magic packet, periodic checks with timestamps, and elapsed time on wake`() =
        runTest(testDispatcher) {
            val prefs = FakeTargetRepository()
            val wol = FakeWolRepository()
            val probe = FakeServerProbeRepository(succeedOnAttempt = 3)
            var currentSeconds = 0
            val viewModel = WolViewModel(
                prefsRepo = prefs,
                wolRepo = wol,
                probeRepo = probe,
                nowProvider = { LocalTime.of(23, 10, currentSeconds) },
                elapsedMsProvider = { testScheduler.currentTime },
            )
            runCurrent()

            viewModel.wakeServer()
            runCurrent()

            // Attempt 2 at +3s
            currentSeconds = 3
            advanceTimeBy(3.seconds)
            runCurrent()

            // Attempt 3 at +6s -> Server Online
            currentSeconds = 6
            advanceTimeBy(3.seconds)
            runCurrent()

            val logs = viewModel.uiState.value.logs
            assertEquals(6, logs.size)

            assertEquals("23:10:00", logs[0].timestamp)
            val packetSent = logs[0].event as ActivityLogEvent.MagicPacketSent
            assertEquals(TEST_MAC, packetSent.macAddress)
            assertEquals(TEST_BROADCAST_IP, packetSent.broadcastIp)

            assertTrue(logs[1].event is ActivityLogEvent.BootVerificationStarted)

            val check1 = logs[2].event as ActivityLogEvent.HealthCheckAttempt
            assertEquals(1, check1.attemptNumber)
            assertFalse(check1.isOpen)

            assertEquals("23:10:03", logs[3].timestamp)
            val check2 = logs[3].event as ActivityLogEvent.HealthCheckAttempt
            assertEquals(2, check2.attemptNumber)
            assertFalse(check2.isOpen)

            assertEquals("23:10:06", logs[4].timestamp)
            val check3 = logs[4].event as ActivityLogEvent.HealthCheckAttempt
            assertEquals(3, check3.attemptNumber)
            assertTrue(check3.isOpen)

            assertEquals("23:10:06", logs[5].timestamp)
            val onlineEvent = logs[5].event as ActivityLogEvent.ServerOnline
            assertEquals(BootVerificationConfig.DEFAULT_SERVER_IP, onlineEvent.serverIp)
            assertEquals(BootVerificationConfig.DEFAULT_PROBE_PORT, onlineEvent.probePort)
            assertEquals(6_000L, onlineEvent.elapsedMs)
        }

    @Test
    fun `logs screen state supports open, clear, close, and failed packet logging`() =
        runTest(testDispatcher) {
            val prefs = FakeTargetRepository()
            val wol = FakeWolRepository(nextResult = Result.failure(WolFailure.NoNetwork("No network")))
            val viewModel = WolViewModel(
                prefsRepo = prefs,
                wolRepo = wol,
                probeRepo = FakeServerProbeRepository(),
                nowProvider = { LocalTime.of(12, 0, 0) },
            )
            runCurrent()

            viewModel.wakeServer()
            runCurrent()

            val logs = viewModel.uiState.value.logs
            assertEquals(1, logs.size)
            assertEquals("12:00:00", logs[0].timestamp)
            assertTrue(logs[0].event is ActivityLogEvent.MagicPacketFailed)

            viewModel.openLogs()
            assertTrue(viewModel.uiState.value.isLogsScreenOpen)

            viewModel.clearLogs()
            assertTrue(viewModel.uiState.value.logs.isEmpty())

            viewModel.closeLogs()
            assertFalse(viewModel.uiState.value.isLogsScreenOpen)
        }

    @Test
    fun `logs persist via ActivityLogRepository and auto-clear at 1000 entries`() =
        runTest(testDispatcher) {
            val existing = List(998) { index ->
                ActivityLogEntry(
                    id = "old-$index",
                    timestamp = "08:00:00",
                    event = ActivityLogEvent.EnteredSleepMode,
                )
            }
            val logRepo = FakeActivityLogRepository(initialLogs = existing)
            val viewModel = WolViewModel(
                prefsRepo = FakeTargetRepository(),
                wolRepo = FakeWolRepository(),
                probeRepo = FakeServerProbeRepository(),
                logRepo = logRepo,
            )
            runCurrent()

            assertEquals(998, viewModel.uiState.value.logs.size)

            // 999th entry stays persisted
            viewModel.enterSleepMode()
            runCurrent()
            assertEquals(999, viewModel.uiState.value.logs.size)
            assertEquals(999, logRepo.entries.size)

            // 1000th entry triggers automatic clear on both UI state and repository
            viewModel.enterSleepMode()
            runCurrent()
            assertTrue(viewModel.uiState.value.logs.isEmpty())
            assertTrue(logRepo.entries.isEmpty())
        }

    @Test
    fun `clearLogs clears repository even before reaching 1000 entries`() =
        runTest(testDispatcher) {
            val logRepo = FakeActivityLogRepository(
                initialLogs = listOf(
                    ActivityLogEntry(
                        id = "persisted-1",
                        timestamp = "09:00:00",
                        event = ActivityLogEvent.EnteredSleepMode,
                    ),
                ),
            )
            val viewModel = WolViewModel(
                prefsRepo = FakeTargetRepository(),
                wolRepo = FakeWolRepository(),
                probeRepo = FakeServerProbeRepository(),
                logRepo = logRepo,
            )
            runCurrent()
            assertEquals(1, viewModel.uiState.value.logs.size)

            viewModel.clearLogs()
            runCurrent()

            assertTrue(viewModel.uiState.value.logs.isEmpty())
            assertTrue(logRepo.entries.isEmpty())
        }

    private class FakeActivityLogRepository(
        initialLogs: List<ActivityLogEntry> = emptyList(),
    ) : ActivityLogRepository {
        val entries = initialLogs.toMutableList()

        override suspend fun loadLogs(): List<ActivityLogEntry> = entries.toList()

        override suspend fun appendLog(entry: ActivityLogEntry): List<ActivityLogEntry> {
            entries.add(entry)
            if (entries.size >= ActivityLogRepository.MAX_LOG_ENTRIES) {
                entries.clear()
            }
            return entries.toList()
        }

        override suspend fun clearLogs() {
            entries.clear()
        }
    }

    private class FakeTargetRepository(
        initialStore: TargetStore = TargetStore(
            targets = listOf(SAMPLE_TARGET),
            selectedTargetId = SAMPLE_TARGET.id,
        ),
    ) : TargetRepository {
        var savedStore: TargetStore = initialStore

        override suspend fun loadStore(): TargetStore = savedStore

        override suspend fun saveStore(store: TargetStore) {
            savedStore = store
        }

        override suspend fun resetToDefault(): TargetStore {
            val defaults = TargetStore()
            savedStore = defaults
            return defaults
        }
    }

    private class FakeWolRepository(
        private val nextResult: Result<Unit> = Result.success(Unit),
    ) : WolRepository {
        var lastSentTarget: WolTarget? = null
        var sendCount = 0

        override suspend fun sendMagicPacket(target: WolTarget): Result<Unit> {
            lastSentTarget = target
            sendCount++
            return nextResult
        }
    }

    private class FakeServerProbeRepository(
        private val succeedOnAttempt: Int = 1,
    ) : ServerProbeRepository {
        var attempts = 0

        override suspend fun isPortOpen(
            ip: String,
            port: Int,
            connectTimeoutMs: Int,
        ): Boolean {
            attempts++
            return attempts >= succeedOnAttempt
        }
    }

    private class EndpointAwareProbeRepository(
        private val onlineEndpoints: Set<Pair<String, Int>>,
        private val succeedAfterAttempt: Int = 1,
    ) : ServerProbeRepository {
        val probedEndpoints = mutableListOf<Pair<String, Int>>()
        val lastProbedEndpoint: Pair<String, Int>?
            get() = probedEndpoints.lastOrNull()

        override suspend fun isPortOpen(
            ip: String,
            port: Int,
            connectTimeoutMs: Int,
        ): Boolean {
            val endpoint = ip to port
            probedEndpoints.add(endpoint)
            val endpointAttempts = probedEndpoints.count { it == endpoint }
            return (endpoint in onlineEndpoints) && (endpointAttempts >= succeedAfterAttempt)
        }
    }

    private companion object {
        const val TEST_MAC = "02:4A:9F:3C:7E:11"
        const val TEST_BROADCAST_IP = "192.168.10.255"
        val SAMPLE_TARGET = SavedTarget(
            id = SavedTarget.DEFAULT_ID,
            target = WolTarget(
                name = "Home Server",
                macAddress = TEST_MAC,
                broadcastIp = TEST_BROADCAST_IP,
            ),
        )
    }
}
