package me.magnum.melonds.ui.emulator

import android.content.Context
import android.content.DialogInterface
import android.content.Intent
import android.content.res.Configuration
import android.hardware.display.DisplayManager
import android.hardware.input.InputManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.view.Display
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.annotation.StringRes
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import androidx.core.os.ConfigurationCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.isGone
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.lifecycle.DEFAULT_ARGS_KEY
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.MutableCreationExtras
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import com.squareup.picasso.Picasso
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.launch
import me.magnum.melonds.MelonEmulator
import me.magnum.melonds.R
import me.magnum.melonds.common.PermissionHandler
import me.magnum.melonds.databinding.ActivityEmulatorBinding
import me.magnum.melonds.domain.model.ConsoleType
import me.magnum.melonds.domain.model.ControllerConfiguration
import me.magnum.melonds.domain.model.FpsCounterPosition
import me.magnum.melonds.domain.model.Rect
import me.magnum.melonds.domain.model.SaveStateSlot
import me.magnum.melonds.domain.model.layout.Insets
import me.magnum.melonds.domain.model.layout.LayoutComponent
import me.magnum.melonds.domain.model.layout.ScreenFold
import me.magnum.melonds.domain.model.rewind.RewindWindowPosition
import me.magnum.melonds.domain.model.rom.Rom
import me.magnum.melonds.domain.model.rom.config.RomGbaSlotConfig
import me.magnum.melonds.domain.model.ui.Orientation
import me.magnum.melonds.extensions.insetsControllerCompat
import me.magnum.melonds.extensions.setLayoutOrientation
import me.magnum.melonds.foldds.LocalContentTurn
import me.magnum.melonds.foldds.RotationSetting
import me.magnum.melonds.foldds.password.PasswordGuide
import me.magnum.melonds.foldds.password.PasswordScannerActivity
import me.magnum.melonds.foldds.password.PasswordTyper
import me.magnum.melonds.foldds.password.RescuePassword
import me.magnum.melonds.foldds.turnContent
import me.magnum.melonds.impl.emulator.LifecycleOwnerProvider
import me.magnum.melonds.impl.layout.DeviceLayoutDisplayMapper
import me.magnum.melonds.impl.layout.SecondaryDisplaySelector
import me.magnum.melonds.impl.system.AppForegroundStateObserver
import me.magnum.melonds.parcelables.RomInfoParcelable
import me.magnum.melonds.foldds.ConsoleComponentViewBuilderFactory
import me.magnum.melonds.foldds.ConsoleSkinRepository
import me.magnum.melonds.foldds.ConsoleStyleActivity
import me.magnum.melonds.foldds.FoldConsole
import me.magnum.melonds.foldds.PressTracker
import me.magnum.melonds.foldds.ResolutionSetting
import me.magnum.melonds.parcelables.RomParcelable
import me.magnum.melonds.ui.cheats.CheatsActivity
import me.magnum.melonds.ui.common.rom.EmulatorLaunchValidatorDelegate
import me.magnum.melonds.ui.emulator.component.EmulatorOverlayTracker
import me.magnum.melonds.ui.emulator.input.ConnectedControllerManager
import me.magnum.melonds.ui.emulator.input.EmulatorMotionManager
import me.magnum.melonds.ui.emulator.input.EmulatorRumbleManager
import me.magnum.melonds.ui.emulator.input.FrontendInputHandler
import me.magnum.melonds.ui.emulator.input.INativeInputListener
import me.magnum.melonds.ui.emulator.input.InputProcessor
import me.magnum.melonds.ui.emulator.input.MelonTouchHandler
import me.magnum.melonds.ui.emulator.model.EmulatorOverlay
import me.magnum.melonds.ui.emulator.model.EmulatorState
import me.magnum.melonds.ui.emulator.model.EmulatorUiEvent
import me.magnum.melonds.ui.emulator.model.LaunchArgs
import me.magnum.melonds.ui.emulator.model.PauseMenu
import me.magnum.melonds.ui.emulator.model.RAEventUi
import me.magnum.melonds.ui.emulator.model.RewindWindowState
import me.magnum.melonds.ui.emulator.model.RumbleEvent
import me.magnum.melonds.ui.emulator.model.RuntimeInputLayoutConfiguration
import me.magnum.melonds.ui.emulator.model.ToastEvent
import me.magnum.melonds.ui.emulator.render.ChoreographerFrameRenderer
import me.magnum.melonds.ui.emulator.render.ChoreographerFrameRendererFactory
import me.magnum.melonds.ui.emulator.render.ExternalPresentation
import me.magnum.melonds.ui.emulator.render.FrameRenderCoordinator
import me.magnum.melonds.ui.emulator.rewind.model.RewindWindow
import me.magnum.melonds.ui.emulator.rom.RomPauseMenuOption
import me.magnum.melonds.ui.emulator.rom.SaveStateAdapter
import me.magnum.melonds.ui.emulator.ui.AchievementListDialog
import me.magnum.melonds.ui.emulator.ui.AchievementUpdatesUi
import me.magnum.melonds.ui.emulator.ui.PendingSubmissionsDialog
import me.magnum.melonds.ui.emulator.ui.RewindWindowUi
import me.magnum.melonds.ui.layouteditor.model.LayoutTarget
import me.magnum.melonds.ui.settings.SettingsActivity
import me.magnum.melonds.ui.theme.MelonTheme
import java.text.SimpleDateFormat
import javax.inject.Inject

@AndroidEntryPoint
class EmulatorActivity : AppCompatActivity() {
    companion object {
        const val KEY_ROM = "rom"
        const val KEY_PATH = "PATH"
        const val KEY_URI = "uri"
        const val KEY_BOOT_FIRMWARE_CONSOLE = "boot_firmware_console"
        const val KEY_BOOT_FIRMWARE_ONLY = "boot_firmware_only"

        fun getRomEmulatorActivityIntent(context: Context, rom: Rom): Intent {
            return Intent(context, EmulatorActivity::class.java).apply {
                putExtra(KEY_ROM, RomParcelable(rom))
            }
        }

        fun getFirmwareEmulatorActivityIntent(context: Context, consoleType: ConsoleType): Intent {
            return Intent(context, EmulatorActivity::class.java).apply {
                putExtra(KEY_BOOT_FIRMWARE_ONLY, true)
                putExtra(KEY_BOOT_FIRMWARE_CONSOLE, consoleType.ordinal)
            }
        }
    }

    private lateinit var binding: ActivityEmulatorBinding
    private val viewModel: EmulatorViewModel by viewModels(
        extrasProducer = {
            val extras = MutableCreationExtras(defaultViewModelCreationExtras)
            // Inject intent data into view-model creation extras to make it accessible through the SavedStateHandle
            intent.data?.let { dataUri ->
                val existingExtras = extras[DEFAULT_ARGS_KEY]?.let { Bundle(it) } ?: Bundle()
                existingExtras.putString(KEY_URI, dataUri.toString())
                extras[DEFAULT_ARGS_KEY] = existingExtras
            }
            extras
        }
    )

    @Inject
    lateinit var secondaryDisplaySelector: SecondaryDisplaySelector

    @Inject
    lateinit var deviceLayoutDisplayMapper: DeviceLayoutDisplayMapper

    @Inject
    lateinit var picasso: Picasso

    @Inject
    lateinit var permissionHandler: PermissionHandler

    @Inject
    lateinit var lifecycleOwnerProvider: LifecycleOwnerProvider

    @Inject
    lateinit var appForegroundStateObserver: AppForegroundStateObserver

    @Inject
    lateinit var consoleSkinRepository: ConsoleSkinRepository

    @Inject
    lateinit var resolutionSetting: ResolutionSetting

    @Inject
    lateinit var rotationSetting: RotationSetting

    @Inject
    lateinit var passwordGuide: PasswordGuide

    private lateinit var foldConsole: FoldConsole
    private lateinit var pressTracker: PressTracker
    // The dialog that is currently open, if it's one that can be closed when the phone is folded
    private var dismissibleDialog: AlertDialog? = null
    private val contentTurn = mutableIntStateOf(0)
    private var cutoutInsets = androidx.core.graphics.Insets.NONE
    private val hideMessage = Runnable { binding.textMessage.isGone = true }

    private var presentation: ExternalPresentation? = null

    private lateinit var handler: Handler
    private val displayListener = object : DisplayManager.DisplayListener {

        override fun onDisplayAdded(displayId: Int) {
            runOnUiThread {
                updateDisplays()
            }
        }

        override fun onDisplayRemoved(displayId: Int) {
            runOnUiThread {
                updateDisplays()
            }
        }

        override fun onDisplayChanged(displayId: Int) {
            updateDisplays()
            // Turning the phone from one side to the other does not change the configuration, because the window keeps its size
            foldConsole.updateTurn()
        }
    }

    private val connectedControllerManager = ConnectedControllerManager()
    private lateinit var emulatorLaunchValidatorDelegate: EmulatorLaunchValidatorDelegate
    private lateinit var emulatorRumbleManager: EmulatorRumbleManager
    private lateinit var emulatorMotionManager: EmulatorMotionManager
    private lateinit var frameRenderCoordinator: FrameRenderCoordinator
    private lateinit var choreographerFrameRenderer: ChoreographerFrameRenderer
    private lateinit var mainScreenRenderer: DSRenderer
    private lateinit var melonTouchHandler: MelonTouchHandler
    private lateinit var nativeInputListener: INativeInputListener
    private val frontendInputHandler = object : FrontendInputHandler() {
        var fastForwardEnabled = false
            private set
        var microphoneEnabled = true
            private set

        override fun onSoftInputTogglePressed() {
            binding.viewLayoutControls.toggleSoftInputVisibility()
            presentation?.layoutView?.toggleSoftInputVisibility()
        }

        override fun onPausePressed() {
            viewModel.pauseEmulator(true)
        }

        override fun onFastForwardPressed() {
            fastForwardEnabled = !fastForwardEnabled
            binding.viewLayoutControls.setLayoutComponentToggleState(LayoutComponent.BUTTON_FAST_FORWARD_TOGGLE, fastForwardEnabled)
            presentation?.layoutView?.setLayoutComponentToggleState(LayoutComponent.BUTTON_FAST_FORWARD_TOGGLE, fastForwardEnabled)
            MelonEmulator.setFastForwardEnabled(fastForwardEnabled)
        }

        override fun onMicrophonePressed() {
            microphoneEnabled = !microphoneEnabled
            binding.viewLayoutControls.setLayoutComponentToggleState(LayoutComponent.BUTTON_MICROPHONE_TOGGLE, microphoneEnabled)
            presentation?.layoutView?.setLayoutComponentToggleState(LayoutComponent.BUTTON_MICROPHONE_TOGGLE, microphoneEnabled)
            MelonEmulator.setMicrophoneEnabled(microphoneEnabled)
        }

        override fun onResetPressed() {
            viewModel.resetEmulator()
        }

        override fun onSwapScreens() {
            swapScreen()
        }

        override fun onQuickSave() {
            // Both resume the game when they finish
            if (!foldConsole.mustGameStayPaused) viewModel.doQuickSave()
        }

        override fun onQuickLoad() {
            if (!foldConsole.mustGameStayPaused) viewModel.doQuickLoad()
        }

        override fun onRewind() {
            viewModel.onOpenRewind()
        }
    }
    private val settingsLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        viewModel.onSettingsChanged()
        setupSustainedPerformanceMode()
        setupFpsCounter()
        resumeEmulatorIfOpen()
    }
    private val cheatsLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        viewModel.onCheatsChanged()
        resumeEmulatorIfOpen()
    }
    private val consoleStyleLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        resumeEmulatorIfOpen()
    }
    private val passwordScannerLauncher = registerForActivityResult(PasswordScannerActivity.Contract()) { password ->
        // The game is resumed when this activity is
        if (password != null) typePassword(password)
    }
    private var passwordJob: Job? = null
    private val passwordTyper = PasswordTyper(object : PasswordTyper.Game {
        override suspend fun captureTouchScreen() = viewModel.captureTouchScreen()

        override suspend fun tapTouchScreen(coordinates: IntArray, holdFrames: Int, gapFrames: Int) {
            MelonEmulator.setFastForwardEnabled(true)
            try {
                MelonEmulator.tapScreen(coordinates, holdFrames, gapFrames)
                while (MelonEmulator.isTappingScreen()) delay(20)
            } finally {
                MelonEmulator.setFastForwardEnabled(frontendInputHandler.fastForwardEnabled)
            }
        }
    })
    private val permissionRequestLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        lifecycleScope.launch {
            it.keys.forEach { permission ->
                permissionHandler.notifyPermissionStatusUpdated(permission)
            }
        }
    }
    private val backPressedCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            handleBackPressed()
        }
    }

    private val rewindWindowState = mutableStateOf<RewindWindowState>(RewindWindowState.Hidden)
    private val showAchievementList = mutableStateOf(false)
    private val showPendingSubmissionsDialog = mutableStateOf(false)

    private val activeOverlays = EmulatorOverlayTracker(
        onOverlaysCleared = {
            // While the lid is black, the screen must be able to turn off
            if (!foldConsole.mustGameStayPaused) disableScreenTimeOut()
            presentation?.setPauseOverlayVisibility(false)
        },
        onOverlaysPresent = {
            enableScreenTimeOut()
            presentation?.setPauseOverlayVisibility(true)
        }
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handler = Handler(mainLooper)
        lifecycleOwnerProvider.setCurrentLifecycleOwner(this)
        binding = ActivityEmulatorBinding.inflate(layoutInflater)
        supportRequestWindowFeature(Window.FEATURE_NO_TITLE)
        setContentView(binding.root)
        setupFullscreen()
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, windowInsets ->
            val insets = windowInsets.getInsets(WindowInsetsCompat.Type.displayCutout())
            cutoutInsets = insets
            updateFpsMargins()

            val uiInsets = Insets(insets.left, insets.top, insets.right, insets.bottom)
            viewModel.setUiInsets(uiInsets)

            WindowInsetsCompat.CONSUMED
        }

        onBackPressedDispatcher.addCallback(backPressedCallback)

        emulatorLaunchValidatorDelegate = EmulatorLaunchValidatorDelegate(this, object : EmulatorLaunchValidatorDelegate.Callback {
            override fun onRomValidated(rom: Rom) {
                viewModel.onRomLaunchValidated(rom)
            }

            override fun onFirmwareValidated(consoleType: ConsoleType) {
                viewModel.onFirmwareLaunchValidated(consoleType)
            }

            override fun onValidationAborted() {
                finish()
            }
        })
        emulatorRumbleManager = EmulatorRumbleManager(this, lifecycleScope, connectedControllerManager)
        emulatorMotionManager = EmulatorMotionManager(this, lifecycleScope, connectedControllerManager) { contentTurn.intValue }
        frameRenderCoordinator = FrameRenderCoordinator()
        choreographerFrameRenderer = ChoreographerFrameRendererFactory.createFrameRenderer(frameRenderCoordinator)
        melonTouchHandler = MelonTouchHandler()
        pressTracker = PressTracker(melonTouchHandler) {
            binding.viewLayoutControls.setPressedInputs(it)
        }
        foldConsole = FoldConsole(this, binding.viewConsoleShell, binding.viewLid, object : FoldConsole.Host {
            override fun setConsoleLidClosed(closed: Boolean) = melonTouchHandler.setLidClosed(closed)

            override fun pauseGame() = viewModel.pauseEmulator(false)

            override fun resumeGame() = viewModel.resumeEmulator()

            override fun hasOpenDialogs() = activeOverlays.hasActiveOverlays()

            override fun closeDialogs() {
                dismissibleDialog?.cancel()
                if (showAchievementList.value) closeAchievementList()
                if (showPendingSubmissionsDialog.value) closePendingSubmissionsDialog()
            }

            override fun onConsoleChanged() {
                setupSoftInput(viewModel.runtimeLayout.value)
            }

            override fun onConsoleTurned() = turnConsole()
        })
        foldConsole.rotation = rotationSetting.current
        mainScreenRenderer = DSRenderer(this)
        binding.surfaceMain.apply {
            setRenderer(mainScreenRenderer)
        }

        binding.textFps.visibility = View.INVISIBLE
        binding.viewLayoutControls.setLayoutComponentViewBuilderFactory(RuntimeLayoutComponentViewBuilderFactory())
        binding.viewLayoutControls.apply {
            setFrontendInputHandler(frontendInputHandler)
            setSystemInputHandler(pressTracker)
        }

        val layoutChangeListener = View.OnLayoutChangeListener { _, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
            val oldWith = oldRight - oldLeft
            val oldHeight = oldBottom - oldTop

            val newWidth = right - left
            val newHeight = bottom - top

            if (newWidth != oldWith || newHeight != oldHeight) {
                updateRendererScreenAreas()
                viewModel.setUiSize(newWidth, newHeight)
                if (foldConsole.isSupported) {
                    // The regular layout may be the same for both sizes, but the console never is. Views can't be replaced in the middle of a layout pass
                    handler.post { setupSoftInput(viewModel.runtimeLayout.value) }
                }
            }
        }
        binding.viewLayoutControls.addOnLayoutChangeListener(layoutChangeListener)

        updateOrientation(resources.configuration)
        disableScreenTimeOut()

        binding.layoutCompose.setContent {
            MelonTheme {
                val achievementsViewModel = viewModels<EmulatorRetroAchievementsViewModel>().value

                LaunchedEffect(Unit) {
                    viewModel.achievementsEvent.filterIsInstance<RAEventUi.Reset>().collect {
                        achievementsViewModel.onSessionReset()
                    }
                }

                CompositionLocalProvider(LocalContentTurn provides contentTurn.intValue) {
                    AchievementUpdatesUi(viewModel)

                    RewindWindowUi(
                        state = rewindWindowState.value,
                        onRewindSaveStateSelected = { state ->
                            viewModel.rewindToState(state)
                            closeRewindWindow()
                        },
                        onDismiss = ::closeRewindWindow,
                    )

                    if (showAchievementList.value) {
                        AchievementListDialog(
                            viewModel = achievementsViewModel,
                            onDismiss = ::closeAchievementList,
                        )
                    }

                    if (showPendingSubmissionsDialog.value) {
                        PendingSubmissionsDialog(
                            pendingSubmissionsSummaryFlow = viewModel.pendingSubmissionsSummary,
                            onExit = { viewModel.exitEmulator(force = true) },
                            onCancel = ::closePendingSubmissionsDialog,
                        )
                    }
                }
            }
        }

        lifecycleScope.launch {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                permissionHandler.observePermissionRequests().collect {
                    permissionRequestLauncher.launch(arrayOf(it))
                }
            }
        }

        lifecycleScope.launch {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.runtimeLayout.collectLatest {
                    setupSoftInput(it)
                }
            }
        }
        lifecycleScope.launch {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                consoleSkinRepository.skin.collect {
                    foldConsole.skin = it
                }
            }
        }
        lifecycleScope.launch {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.controllerConfiguration.collect {
                    setupInputHandling(it)
                    connectedControllerManager.setCurrentControllerConfiguration(it)
                }
            }
        }
        lifecycleScope.launch {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                connectedControllerManager.controllersState.collect {
                    binding.viewLayoutControls.setConnectedControllersState(it)
                    presentation?.layoutView?.setConnectedControllersState(it)
                }
            }
        }
        lifecycleScope.launch {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.mainScreenBackground.collectLatest {
                    mainScreenRenderer.setBackground(it)
                }
            }
        }
        lifecycleScope.launch {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.secondaryScreenBackground.collectLatest {
                    presentation?.updateBackground(it)
                }
            }
        }
        lifecycleScope.launch {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.runtimeRendererConfiguration.collectLatest {
                    if (it != null) {
                        frameRenderCoordinator.setRenderStrategy(it.renderStrategy)
                    }
                    mainScreenRenderer.updateRendererConfiguration(it)
                    presentation?.updateRendererConfiguration(it)
                }
            }
        }
        lifecycleScope.launch {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.currentFps.collectLatest {
                    if (it == null) {
                        binding.textFps.text = null
                    } else {
                        binding.textFps.text = getString(R.string.info_fps, it)
                    }
                }
            }
        }
        lifecycleScope.launch {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.toastEvent.collectLatest {
                    val (message, duration) = when (it) {
                        ToastEvent.GbaLoadFailed -> R.string.error_load_gba_rom to Toast.LENGTH_SHORT
                        ToastEvent.QuickSaveSuccessful -> R.string.saved to Toast.LENGTH_SHORT
                        ToastEvent.QuickLoadSuccessful -> R.string.loaded to Toast.LENGTH_SHORT
                        ToastEvent.RewindNotEnabled -> R.string.rewind_not_enabled to Toast.LENGTH_SHORT
                        ToastEvent.RewindNotAvailableWhileRAHardcoreModeEnabled -> R.string.rewind_unavailable_ra_hardcore_enabled to Toast.LENGTH_LONG
                        ToastEvent.StateLoadFailed -> R.string.failed_load_state to Toast.LENGTH_SHORT
                        ToastEvent.StateSaveFailed -> R.string.failed_save_state to Toast.LENGTH_SHORT
                        ToastEvent.StateStateDoesNotExist -> R.string.cant_load_empty_slot to Toast.LENGTH_SHORT
                        ToastEvent.CannotUseSaveStatesWhenRAHardcoreIsEnabled -> R.string.save_states_unavailable_ra_hardcore_enabled to Toast.LENGTH_LONG
                        ToastEvent.CannotLoadStateWhenRunningFirmware,
                        ToastEvent.CannotSaveStateWhenRunningFirmware -> R.string.save_states_not_supported to Toast.LENGTH_LONG
                        ToastEvent.CannotSwitchRetroAchievementsMode -> R.string.retro_achievements_relaunch_to_apply_settings to Toast.LENGTH_LONG
                        ToastEvent.GbaModeNotSupported -> R.string.emulator_stop_gba_mode_unsupported to Toast.LENGTH_SHORT
                        ToastEvent.InternalError -> R.string.emulator_stop_internal_error to Toast.LENGTH_LONG
                    }

                    showMessage(message, duration)
                }
            }
        }
        lifecycleScope.launch {
            lifecycle.repeatOnLifecycle(Lifecycle.State.CREATED) {
                viewModel.uiEvent.collectLatest {
                    when (it) {
                        EmulatorUiEvent.CloseEmulator -> {
                            choreographerFrameRenderer.stopRendering()
                            presentation?.dismiss()
                            finish()
                        }
                        is EmulatorUiEvent.OpenScreen.CheatsScreen -> {
                            val intent = Intent(this@EmulatorActivity, CheatsActivity::class.java)
                            intent.putExtra(CheatsActivity.KEY_ROM_INFO, RomInfoParcelable.fromRomInfo(it.romInfo))
                            cheatsLauncher.launch(intent)
                        }
                        EmulatorUiEvent.OpenScreen.SettingsScreen -> {
                            val settingsIntent = Intent(this@EmulatorActivity, SettingsActivity::class.java)
                            settingsLauncher.launch(settingsIntent)
                        }
                        is EmulatorUiEvent.ShowPauseMenu -> showPauseMenu(it.pauseMenu)
                        is EmulatorUiEvent.ShowRewindWindow -> showRewindWindow(it.rewindWindow, it.windowPosition)
                        is EmulatorUiEvent.ShowRomSaveStates -> {
                            showSaveStateSlotsDialog(it.saveStates) { slot ->
                                if (it.reason == EmulatorUiEvent.ShowRomSaveStates.Reason.SAVING) {
                                    viewModel.saveStateToSlot(slot)
                                } else {
                                    viewModel.loadStateFromSlot(slot)
                                }
                            }
                        }
                        EmulatorUiEvent.ShowAchievementList -> {
                            activeOverlays.addActiveOverlay(EmulatorOverlay.ACHIEVEMENTS_DIALOG)
                            showAchievementList.value = true
                        }
                        EmulatorUiEvent.ShowPendingSubmissionsDialog -> {
                            activeOverlays.addActiveOverlay(EmulatorOverlay.PENDING_SUBMISSION_CONFIRM_EXIT)
                            showPendingSubmissionsDialog.value = true
                        }
                    }
                }
            }
        }
        lifecycleScope.launch {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.rumbleEvent.collect {
                    when (it) {
                        is RumbleEvent.RumbleStart -> emulatorRumbleManager.startRumbling()
                        RumbleEvent.RumbleStop -> emulatorRumbleManager.stopRumbling()
                    }
                }
            }
        }
        lifecycleScope.launch {
            lifecycle.repeatOnLifecycle(Lifecycle.State.CREATED) {
                viewModel.emulatorState.collectLatest {
                    foldConsole.onGameLoaded(it.isRunning())
                    when (it) {
                        is EmulatorState.Uninitialized -> {
                            binding.viewLayoutControls.isInvisible = true
                            binding.textFps.isGone = true
                            binding.textLoading.isGone = true
                        }
                        is EmulatorState.ValidatingFirmware -> {
                            showLoadingState()
                            emulatorMotionManager.stop()
                            emulatorLaunchValidatorDelegate.validateFirmware(it.consoleType)
                        }
                        is EmulatorState.ValidatingRom -> {
                            showLoadingState()
                            emulatorMotionManager.stop()
                            emulatorLaunchValidatorDelegate.validateRom(it.rom)
                        }
                        EmulatorState.LoadingFirmware,
                        EmulatorState.LoadingRom -> showLoadingState()
                        is EmulatorState.RunningRom,
                        is EmulatorState.RunningFirmware -> {
                            setupSustainedPerformanceMode()
                            setupFpsCounter()
                            binding.textLoading.isGone = true
                            binding.viewLayoutControls.isVisible = true
                            backPressedCallback.isEnabled = true
                            if (it is EmulatorState.RunningRom) {
                                startMotionManagerIfNeeded(it.rom)
                            }
                        }
                        is EmulatorState.RomLoadError -> {
                            binding.viewLayoutControls.isInvisible = true
                            binding.textFps.isGone = true
                            binding.textLoading.isGone = true
                            showRomLoadErrorDialog()
                        }
                        is EmulatorState.FirmwareLoadError -> {
                            binding.viewLayoutControls.isInvisible = true
                            binding.textFps.isGone = true
                            binding.textLoading.isGone = true
                            showFirmwareLoadErrorDialog(it)
                        }
                        is EmulatorState.RomNotFoundError -> {
                            binding.viewLayoutControls.isInvisible = true
                            binding.textFps.isGone = true
                            binding.textLoading.isGone = true
                            showRomNotFoundDialog(it.romPath)
                        }
                    }
                }
            }
        }
        lifecycleScope.launch {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                WindowInfoTracker.getOrCreate(this@EmulatorActivity).windowLayoutInfo(this@EmulatorActivity).collect {
                    foldConsole.onWindowLayoutChanged(it)
                    val folds = it.displayFeatures.mapNotNull {
                        if (it is FoldingFeature) {
                            ScreenFold(
                                orientation = if (it.orientation == FoldingFeature.Orientation.HORIZONTAL) Orientation.LANDSCAPE else Orientation.PORTRAIT,
                                type = if (it.isSeparating) ScreenFold.FoldType.SEAMLESS else ScreenFold.FoldType.GAP,
                                foldBounds = Rect(it.bounds.left, it.bounds.top, it.bounds.width(), it.bounds.height())
                            )
                        } else {
                            null
                        }
                    }
                    viewModel.setScreenFolds(folds)
                }
            }
        }
        lifecycleScope.launch {
            lifecycle.repeatOnLifecycle(Lifecycle.State.CREATED) {
                appForegroundStateObserver.onAppMovedToBackgroundEvent.collect {
                    presentation?.dismiss()
                    presentation = null
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        updateDisplays()
        foldConsole.onStart()
        getSystemService<DisplayManager>()?.registerDisplayListener(displayListener, null)
        getSystemService<InputManager>()?.registerInputDeviceListener(connectedControllerManager, null)
        connectedControllerManager.startTrackingControllers()
        frameRenderCoordinator.addSurface(binding.surfaceMain)
    }

    private fun updateDisplays() {
        val currentDisplay = ContextCompat.getDisplayOrDefault(this)
        val secondaryDisplay = secondaryDisplaySelector.getSecondaryDisplay(this)

        val displays = deviceLayoutDisplayMapper.mapDisplaysToLayoutDisplays(currentDisplay, secondaryDisplay)
        viewModel.setConnectedDisplays(displays)

        showExternalDisplay(secondaryDisplay)
    }

    private fun showExternalDisplay(secondaryDisplay: Display?) {
        if (presentation?.display?.displayId == secondaryDisplay?.displayId) {
            return
        }

        presentation?.dismiss()
        presentation = null

        if (secondaryDisplay != null) {
            presentation = ExternalPresentation(
                context = this,
                display = secondaryDisplay,
                frameRenderCoordinator = frameRenderCoordinator,
            ).apply {
                layoutView.apply {
                    setLayoutComponentViewBuilderFactory(RuntimeLayoutComponentViewBuilderFactory())
                    setFrontendInputHandler(frontendInputHandler)
                    setSystemInputHandler(melonTouchHandler)
                    viewModel.runtimeLayout.value?.let {
                        updateLayout(it)
                    }

                    setLayoutComponentToggleState(LayoutComponent.BUTTON_FAST_FORWARD_TOGGLE, frontendInputHandler.fastForwardEnabled)
                    setLayoutComponentToggleState(LayoutComponent.BUTTON_MICROPHONE_TOGGLE, frontendInputHandler.microphoneEnabled)
                    setConnectedControllersState(connectedControllerManager.controllersState.value)
                }

                updateRendererConfiguration(viewModel.runtimeRendererConfiguration.value)
                updateBackground(viewModel.secondaryScreenBackground.value)
                if (binding.viewLayoutControls.areScreensSwapped()) {
                    swapScreens()
                }
                if (activeOverlays.hasActiveOverlays()) {
                    setPauseOverlayVisibility(true)
                }

                show()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)

        val launchArgs = LaunchArgs.fromIntent(intent)
        // Invalid arguments. Ignore completely
        if (launchArgs == null)
            return

        val currentState = viewModel.emulatorState.value
        if (currentState.isRunning()) {
            // If the same ROM/firmware is already running, ignore the intent
            if (launchArgs.matchesRunningState(currentState)) {
                return
            }

            viewModel.pauseEmulator(false)

            activeOverlays.addActiveOverlay(EmulatorOverlay.SWITCH_NEW_ROM_DIALOG)
            dismissibleDialog = AlertDialog.Builder(this)
                    .setTitle(getString(R.string.title_emulator_running))
                    .setMessage(getString(R.string.message_stop_emulation))
                    .setPositiveButton(R.string.ok) { _, _ ->
                        setIntent(intent)
                        viewModel.relaunchWithNewArgs(launchArgs)
                    }
                    .setNegativeButton(R.string.no) { dialog, _ ->
                        dialog.cancel()
                    }
                    .setOnDismissListener {
                        onDismissibleDialogClosed(it)
                        activeOverlays.removeActiveOverlay(EmulatorOverlay.SWITCH_NEW_ROM_DIALOG)
                    }
                    .setOnCancelListener {
                        resumeEmulatorIfOpen()
                    }
                    .showTurned()
        }
    }

    override fun onResume() {
        super.onResume()
        choreographerFrameRenderer.startRendering()
        emulatorMotionManager.resume()
        foldConsole.onResume()

        if (!activeOverlays.hasActiveOverlays() && !foldConsole.mustGameStayPaused) {
            disableScreenTimeOut()
            viewModel.resumeEmulator()
        }
    }

    /**
     * Resumes the game unless the phone is folded, in which case it resumes when it's opened again. Does nothing if the activity isn't resumed, because [onResume] takes care of it.
     * Folding the phone closes the open dialogs, and that can happen when the screen is already locked.
     */
    private fun resumeEmulatorIfOpen() {
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) && !foldConsole.mustGameStayPaused) {
            viewModel.resumeEmulator()
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        setupFullscreen()
    }

    private fun setupFullscreen() {
        window.insetsControllerCompat?.let {
            it.hide(WindowInsetsCompat.Type.navigationBars())
            it.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    private fun startMotionManagerIfNeeded(rom: Rom) {
        val gbaSlotConfig = rom.config.gbaSlotConfig
        if (gbaSlotConfig is RomGbaSlotConfig.MotionPakHomebrew || gbaSlotConfig is RomGbaSlotConfig.MotionPakRetail) {
            emulatorMotionManager.start()
        }
    }

    private fun setupSustainedPerformanceMode() {
        window.setSustainedPerformanceMode(viewModel.isSustainedPerformanceModeEnabled())
    }

    private fun setupFpsCounter() {
        val fpsCounterPosition = viewModel.getFpsCounterPosition()
        if (fpsCounterPosition == FpsCounterPosition.HIDDEN) {
            binding.textFps.isGone = true
        } else {
            binding.textFps.isVisible = true
            val newParams = binding.textFps.layoutParams as ConstraintLayout.LayoutParams
            when (fpsCounterPosition) {
                FpsCounterPosition.TOP_LEFT -> {
                    newParams.topToTop = ConstraintLayout.LayoutParams.PARENT_ID
                    newParams.leftToLeft = ConstraintLayout.LayoutParams.PARENT_ID
                }
                FpsCounterPosition.TOP_CENTER -> {
                    newParams.topToTop = ConstraintLayout.LayoutParams.PARENT_ID
                    newParams.leftToLeft = ConstraintLayout.LayoutParams.PARENT_ID
                    newParams.rightToRight = ConstraintLayout.LayoutParams.PARENT_ID
                }
                FpsCounterPosition.TOP_RIGHT -> {
                    newParams.topToTop = ConstraintLayout.LayoutParams.PARENT_ID
                    newParams.rightToRight = ConstraintLayout.LayoutParams.PARENT_ID
                }
                FpsCounterPosition.BOTTOM_LEFT -> {
                    newParams.bottomToBottom = ConstraintLayout.LayoutParams.PARENT_ID
                    newParams.leftToLeft = ConstraintLayout.LayoutParams.PARENT_ID
                }
                FpsCounterPosition.BOTTOM_CENTER -> {
                    newParams.bottomToBottom = ConstraintLayout.LayoutParams.PARENT_ID
                    newParams.leftToLeft = ConstraintLayout.LayoutParams.PARENT_ID
                    newParams.rightToRight = ConstraintLayout.LayoutParams.PARENT_ID
                }
                FpsCounterPosition.BOTTOM_RIGHT -> {
                    newParams.bottomToBottom = ConstraintLayout.LayoutParams.PARENT_ID
                    newParams.rightToRight = ConstraintLayout.LayoutParams.PARENT_ID
                }
                FpsCounterPosition.HIDDEN -> { /* Do nothing here */ }
            }
            binding.textFps.layoutParams = newParams
        }
    }

    private fun setupSoftInput(layoutConfiguration: RuntimeInputLayoutConfiguration?) {
        pressTracker.releaseAll()
        if (layoutConfiguration != null) {
            if (!foldConsole.isSupported) {
                setLayoutOrientation(layoutConfiguration.layoutOrientation)
            }
            with(binding.viewLayoutControls) {
                val consoleLayout = foldConsole.buildLayout(layoutConfiguration, width, height)
                if (consoleLayout != null) {
                    setLayoutComponentViewBuilderFactory(ConsoleComponentViewBuilderFactory(foldConsole.skin))
                    instantiateLayout(consoleLayout, LayoutTarget.MAIN_SCREEN)
                } else {
                    setLayoutComponentViewBuilderFactory(RuntimeLayoutComponentViewBuilderFactory())
                    instantiateLayout(layoutConfiguration, LayoutTarget.MAIN_SCREEN)
                }
                setLayoutComponentToggleState(LayoutComponent.BUTTON_FAST_FORWARD_TOGGLE, frontendInputHandler.fastForwardEnabled)
                setLayoutComponentToggleState(LayoutComponent.BUTTON_MICROPHONE_TOGGLE, frontendInputHandler.microphoneEnabled)
            }
            handler.post {
                updateRendererScreenAreas()
            }

            presentation?.apply {
                updateLayout(layoutConfiguration)
                layoutView.setLayoutComponentToggleState(LayoutComponent.BUTTON_FAST_FORWARD_TOGGLE, frontendInputHandler.fastForwardEnabled)
                layoutView.setLayoutComponentToggleState(LayoutComponent.BUTTON_MICROPHONE_TOGGLE, frontendInputHandler.microphoneEnabled)
            }
        } else {
            binding.viewLayoutControls.destroyLayout()
            presentation?.layoutView?.destroyLayout()
        }
    }

    private fun swapScreen() {
        binding.viewLayoutControls.swapScreens()
        presentation?.swapScreens()

        updateRendererScreenAreas()
    }

    private fun updateRendererScreenAreas() {
        val (topScreen, bottomScreen) = if (binding.viewLayoutControls.areScreensSwapped()) {
            LayoutComponent.BOTTOM_SCREEN to LayoutComponent.TOP_SCREEN
        } else {
            LayoutComponent.TOP_SCREEN to LayoutComponent.BOTTOM_SCREEN
        }
        val topView = binding.viewLayoutControls.getLayoutComponentView(topScreen)
        val bottomView = binding.viewLayoutControls.getLayoutComponentView(bottomScreen)
        mainScreenRenderer.updateScreenAreas(
            topView?.getRect(),
            bottomView?.getRect(),
            topView?.baseAlpha ?: 1f,
            bottomView?.baseAlpha ?: 1f,
            topView?.onTop ?: false,
            bottomView?.onTop ?: false,
            contentTurn.intValue,
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val exclusionArea = if (binding.viewConsoleShell.isVisible) {
                // The console's buttons are at the edges, where sliding a thumb would be taken for a back gesture
                android.graphics.Rect(0, 0, binding.root.width, binding.root.height)
            } else {
                bottomView?.getRect()?.let { android.graphics.Rect(it.x, it.y, it.right, it.bottom) }
            }
            window?.systemGestureExclusionRects = listOfNotNull(exclusionArea)
        }
    }

    private fun turnConsole() {
        contentTurn.intValue = foldConsole.quarterTurns
        binding.layoutTurned.quarterTurns = foldConsole.quarterTurns
        dismissibleDialog?.turnContent(foldConsole.quarterTurns)
        updateFpsMargins()
        // Turning it upside down keeps the size but moves the crease. Views can't be replaced in the middle of a layout pass
        handler.post { setupSoftInput(viewModel.runtimeLayout.value) }
    }

    /** Keeps the counter away from the camera. */
    private fun updateFpsMargins() {
        val sides = with(cutoutInsets) { listOf(left, top, right, bottom) }
        // Turning the content clockwise puts its left side at the top of the window
        fun side(index: Int) = sides[(index + contentTurn.intValue) % 4]
        binding.textFps.updateLayoutParams<ConstraintLayout.LayoutParams> {
            setMargins(side(0), side(1), side(2), side(3))
        }
    }

    private fun showMessage(@StringRes message: Int, duration: Int) = showMessage(getString(message), duration)

    private fun showMessage(message: String, duration: Int) {
        if (contentTurn.intValue == 0) {
            Toast.makeText(this, message, duration).show()
            return
        }
        binding.textMessage.text = message
        binding.textMessage.isVisible = true
        handler.removeCallbacks(hideMessage)
        handler.postDelayed(hideMessage, if (duration == Toast.LENGTH_LONG) 3500 else 2000)
    }

    private fun showPasswordGuide() {
        activeOverlays.addActiveOverlay(EmulatorOverlay.CHOICE_DIALOG)
        dismissibleDialog = AlertDialog.Builder(this)
            .setTitle(R.string.password_from_photo)
            // Unlike getString, this keeps the bold headings
            .setMessage(getText(R.string.password_guide))
            .setPositiveButton(R.string.password_guide_continue) { _, _ ->
                passwordGuide.wasRead = true
                scanPassword()
            }
            .setOnDismissListener {
                onDismissibleDialogClosed(it)
                activeOverlays.removeActiveOverlay(EmulatorOverlay.CHOICE_DIALOG)
            }
            .setOnCancelListener {
                // Folding the phone also closes it, but then it wasn't the user's decision
                if (!foldConsole.isLidClosed) passwordGuide.wasRead = true
                resumeEmulatorIfOpen()
            }
            .showTurned()
    }

    private fun scanPassword() {
        // Reading the game's screen needs a new frame
        resumeEmulatorIfOpen()
        if (passwordJob?.isActive == true || !viewModel.emulatorState.value.isRunning()) return
        passwordJob = lifecycleScope.launch {
            if (passwordTyper.isScreenOpen()) {
                passwordScannerLauncher.launch(foldConsole.turnOnPhone)
            } else {
                showMessage(R.string.password_open_screen, Toast.LENGTH_LONG)
            }
        }
    }

    /** The game sleeps while the lid is closed. If the phone was just unfolded, the lid may still be closed or close again for a moment, until the system reports the new display. */
    private suspend fun awaitLidOpen() {
        var openChecks = 0
        while (openChecks < 4) {
            delay(50)
            openChecks = if (foldConsole.isLidClosed || !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) 0 else openChecks + 1
        }
    }

    private fun typePassword(password: String) {
        passwordJob?.cancel()
        passwordJob = lifecycleScope.launch {
            awaitLidOpen()
            showMessage(R.string.password_typing, Toast.LENGTH_LONG)
            val message = when (passwordTyper.type(password)) {
                PasswordTyper.Result.TYPED -> {
                    val contents = RescuePassword.parse(password)
                    val text = when (contents?.kind) {
                        RescuePassword.Kind.A_OK -> R.string.password_typed_a_ok
                        RescuePassword.Kind.THANK_YOU -> R.string.password_typed_thank_you
                        else -> R.string.password_typed_sos
                    }
                    getString(text, contents?.teamName.orEmpty())
                }
                PasswordTyper.Result.SCREEN_NOT_OPEN -> getString(R.string.password_open_screen)
                PasswordTyper.Result.TAPS_IGNORED -> getString(R.string.password_taps_ignored)
                PasswordTyper.Result.FAILED -> getString(R.string.password_failed)
            }
            showMessage(message, Toast.LENGTH_LONG)
        }
    }

    /** Must be used instead of [AlertDialog.Builder.show], so that the dialog is turned like the console. */
    private fun AlertDialog.Builder.showTurned(isCancelable: Boolean = true): AlertDialog {
        return show().also { it.turnContent(contentTurn.intValue, isCancelable) }
    }

    private fun setupInputHandling(controllerConfiguration: ControllerConfiguration) {
        nativeInputListener = InputProcessor(controllerConfiguration, melonTouchHandler, frontendInputHandler)
    }

    private fun handleBackPressed() {
        viewModel.pauseEmulator(true)
    }

    /** Dialogs report that they were closed with a delay. By then, the next one may be open already. */
    private fun onDismissibleDialogClosed(dialog: DialogInterface) {
        if (dismissibleDialog === dialog) dismissibleDialog = null
    }

    private fun showPauseMenu(pauseMenu: PauseMenu) {
        if (foldConsole.isLidClosed) {
            // The menu would be shown on top of the lid
            resumeEmulatorIfOpen()
            return
        }

        val menuOptions = pauseMenu.options.filter {
            when (it) {
                RomPauseMenuOption.RESOLUTION -> resolutionSetting.isAvailable
                RomPauseMenuOption.ROTATION -> foldConsole.canTurn
                else -> true
            }
        }
        val options = Array(menuOptions.size) {
            getPauseMenuOptionText(menuOptions[it])
        }

        activeOverlays.addActiveOverlay(EmulatorOverlay.PAUSE_MENU)
        dismissibleDialog = AlertDialog.Builder(this)
                .setTitle(R.string.pause)
                .setItems(options) { _, which ->
                    when (val selectedOption = menuOptions[which]) {
                        RomPauseMenuOption.SCAN_PASSWORD -> if (passwordGuide.wasRead) scanPassword() else showPasswordGuide()
                        RomPauseMenuOption.FAST_FORWARD -> {
                            frontendInputHandler.onFastForwardPressed()
                            resumeEmulatorIfOpen()
                        }
                        RomPauseMenuOption.RESOLUTION -> showResolutionDialog()
                        RomPauseMenuOption.ROTATION -> showRotationDialog()
                        RomPauseMenuOption.CONSOLE_STYLE -> consoleStyleLauncher.launch(Intent(this, ConsoleStyleActivity::class.java))
                        else -> viewModel.onPauseMenuOptionSelected(selectedOption)
                    }
                }
                .setOnDismissListener {
                    onDismissibleDialogClosed(it)
                    activeOverlays.removeActiveOverlay(EmulatorOverlay.PAUSE_MENU)
                }
                .setOnCancelListener {
                    resumeEmulatorIfOpen()
                }
                .showTurned()
    }

    private fun getPauseMenuOptionText(option: PauseMenuOption): String {
        return when (option) {
            RomPauseMenuOption.FAST_FORWARD -> getString(if (frontendInputHandler.fastForwardEnabled) R.string.fast_forward_turn_off else R.string.fast_forward_turn_on)
            RomPauseMenuOption.RESOLUTION -> getString(R.string.resolution_option, resolutionSetting.current.label(this))
            RomPauseMenuOption.ROTATION -> getString(R.string.rotation_option, getString(rotationSetting.current.label))
            else -> getString(option.textResource)
        }
    }

    private fun showResolutionDialog() {
        val resolutions = ResolutionSetting.Resolution.entries
        showChoiceDialog(R.string.resolution, resolutions.map { it.label(this) }, resolutions.indexOf(resolutionSetting.current)) {
            resolutionSetting.current = resolutions[it]
            viewModel.onSettingsChanged()
        }
    }

    private fun showRotationDialog() {
        val rotations = RotationSetting.Rotation.entries
        showChoiceDialog(R.string.rotation, rotations.map { getString(it.label) }, rotations.indexOf(rotationSetting.current)) {
            rotationSetting.current = rotations[it]
            foldConsole.rotation = rotations[it]
        }
    }

    private fun showChoiceDialog(@StringRes title: Int, choices: List<String>, selected: Int, onSelected: (Int) -> Unit) {
        activeOverlays.addActiveOverlay(EmulatorOverlay.CHOICE_DIALOG)
        dismissibleDialog = AlertDialog.Builder(this)
            .setTitle(title)
            .setSingleChoiceItems(choices.toTypedArray(), selected) { dialog, which ->
                onSelected(which)
                dialog.cancel()
            }
            .setNegativeButton(R.string.cancel) { dialog, _ ->
                dialog.cancel()
            }
            .setOnDismissListener {
                onDismissibleDialogClosed(it)
                activeOverlays.removeActiveOverlay(EmulatorOverlay.CHOICE_DIALOG)
            }
            .setOnCancelListener {
                resumeEmulatorIfOpen()
            }
            .showTurned()
    }

    private fun disableScreenTimeOut() {
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun enableScreenTimeOut() {
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (!activeOverlays.hasActiveOverlays() && nativeInputListener.onKeyEvent(event))
            return true

        return super.dispatchKeyEvent(event)
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (!activeOverlays.hasActiveOverlays() && nativeInputListener.onMotionEvent(event))
            return true

        return super.dispatchGenericMotionEvent(event)
    }

    private fun showSaveStateSlotsDialog(slots: List<SaveStateSlot>, onSlotPicked: (SaveStateSlot) -> Unit) {
        val dateFormatter = SimpleDateFormat("EEE, dd MMM yyyy", ConfigurationCompat.getLocales(resources.configuration)[0])
        val timeFormatter = SimpleDateFormat("kk:mm:ss", ConfigurationCompat.getLocales(resources.configuration)[0])
        var dialog: AlertDialog? = null
        var adapter: SaveStateAdapter? = null

        adapter = SaveStateAdapter(
            slots = slots,
            picasso = picasso,
            dateFormat = dateFormatter,
            timeFormat = timeFormatter,
            onSlotSelected = {
                dialog?.dismiss()
                onSlotPicked(it)
            },
            onDeletedSlot = {
                viewModel.deleteSaveStateSlot(it)?.let { newSlots ->
                    adapter?.updateSaveStateSlots(newSlots)
                }
            },
        )

        val recyclerView = RecyclerView(this).apply {
            val layoutManager = LinearLayoutManager(this@EmulatorActivity)
            this.layoutManager = layoutManager
            addItemDecoration(DividerItemDecoration(context, layoutManager.orientation))
            this.adapter = adapter
            descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        }

        activeOverlays.addActiveOverlay(EmulatorOverlay.SAVE_STATES_DIALOG)

        dialog = AlertDialog.Builder(this)
            .setTitle(getString(R.string.save_slot))
            .setView(recyclerView)
            .setNegativeButton(R.string.cancel) { _dialog, _ ->
                _dialog.cancel()
            }
            .setOnDismissListener {
                onDismissibleDialogClosed(it)
                activeOverlays.removeActiveOverlay(EmulatorOverlay.SAVE_STATES_DIALOG)
            }
            .setOnCancelListener {
                resumeEmulatorIfOpen()
            }
            .showTurned()
        dismissibleDialog = dialog
    }

    private fun showRomLoadErrorDialog() {
        activeOverlays.addActiveOverlay(EmulatorOverlay.ROM_LOAD_ERROR_DIALOG)
        AlertDialog.Builder(this)
            .setCancelable(false)
            .setTitle(R.string.error_load_rom)
            .setMessage(R.string.error_load_rom_message)
            .setPositiveButton(R.string.ok) { dialog, _ ->
                dialog.dismiss()
                finish()
            }
            .showTurned(isCancelable = false)
    }

    private fun showRomNotFoundDialog(romPath: String) {
        activeOverlays.addActiveOverlay(EmulatorOverlay.ROM_NOT_FOUND_DIALOG)
        AlertDialog.Builder(this)
            .setTitle(R.string.error_rom_not_found)
            .setMessage(getString(R.string.error_rom_not_found_info, romPath))
            .setPositiveButton(R.string.ok) { _, _ ->
                finish()
            }
            .setOnDismissListener {
                finish()
            }
            .showTurned()
    }

    private fun showFirmwareLoadErrorDialog(error: EmulatorState.FirmwareLoadError) {
        activeOverlays.addActiveOverlay(EmulatorOverlay.FIRMWARE_LOAD_ERROR_DIALOG)
        AlertDialog.Builder(this)
            .setCancelable(false)
            .setTitle(R.string.error_load_firmware)
            .setMessage(resources.getString(R.string.error_load_firmware_message, error.reason.toString()))
            .setPositiveButton(R.string.ok) { dialog, _ ->
                dialog.dismiss()
                finish()
            }
            .showTurned(isCancelable = false)
    }

    private fun showRewindWindow(rewindWindow: RewindWindow, windowPosition: RewindWindowPosition) {
        activeOverlays.addActiveOverlay(EmulatorOverlay.REWIND_WINDOW)
        rewindWindowState.value = RewindWindowState.Visible(rewindWindow, windowPosition)
    }

    private fun closeRewindWindow() {
        activeOverlays.removeActiveOverlay(EmulatorOverlay.REWIND_WINDOW)
        rewindWindowState.value = RewindWindowState.Hidden
        resumeEmulatorIfOpen()
    }

    private fun closeAchievementList() {
        activeOverlays.removeActiveOverlay(EmulatorOverlay.ACHIEVEMENTS_DIALOG)
        resumeEmulatorIfOpen()
        showAchievementList.value = false
    }

    private fun closePendingSubmissionsDialog() {
        activeOverlays.removeActiveOverlay(EmulatorOverlay.PENDING_SUBMISSION_CONFIRM_EXIT)
        resumeEmulatorIfOpen()
        showPendingSubmissionsDialog.value = false
    }

    private fun showLoadingState() {
        binding.viewLayoutControls.isInvisible = true
        binding.textFps.isGone = true
        binding.textLoading.isVisible = true
    }

    private fun updateOrientation(configuration: Configuration) {
        val orientation = if (configuration.orientation == Configuration.ORIENTATION_PORTRAIT) {
            Orientation.PORTRAIT
        } else {
            Orientation.LANDSCAPE
        }
        viewModel.setSystemOrientation(orientation)
    }

    override fun onPause() {
        super.onPause()
        foldConsole.onPause()
        pressTracker.releaseAll()
        enableScreenTimeOut()
        choreographerFrameRenderer.stopRendering()
        emulatorMotionManager.pause()
        viewModel.pauseEmulator(false)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        updateOrientation(newConfig)
        foldConsole.updateTurn()
        // There is an issue in which, after moving the app to a different display, the app reports that it is still running on the previous display. Adding a frame of delay
        // seems to fix the problem.
        handler.post {
            updateDisplays()
            foldConsole.onDisplayChanged()
        }
    }

    override fun onStop() {
        super.onStop()
        foldConsole.onStop()
        getSystemService<DisplayManager>()?.unregisterDisplayListener(displayListener)
        getSystemService<InputManager>()?.unregisterInputDeviceListener(connectedControllerManager)
        connectedControllerManager.stopTrackingControllers()
        frameRenderCoordinator.removeSurface(binding.surfaceMain)
    }

    override fun onDestroy() {
        super.onDestroy()
        foldConsole.onDestroy()
        emulatorMotionManager.stop()
        frameRenderCoordinator.stop()
        presentation?.dismiss()
    }
}
