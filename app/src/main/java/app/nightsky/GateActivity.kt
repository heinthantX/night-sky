package app.nightsky

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.text.InputType
import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.nightsky.core.CodeState
import app.nightsky.core.Gate
import app.nightsky.core.Mood
import app.nightsky.core.NightSky
import app.nightsky.core.Pause
import app.nightsky.core.Reason
import app.nightsky.core.Rules
import app.nightsky.ui.GateScreen
import app.nightsky.ui.NightTheme

enum class Step { BREATHE, CHOOSE, MOOD, REASON, CODE }

/** The pause over a sleeping app. */
class GateActivity : ComponentActivity() {
    companion object {
        /** The app whose pause is visible right now. */
        @Volatile var onScreen: String? = null

        fun intent(c: Context, pkg: String): Intent = Intent(c, GateActivity::class.java)
            // NO_USER_ACTION keeps a video app from shrinking into picture-in-picture over the pause.
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
            .putExtra("pkg", pkg)
    }

    lateinit var gate: Gate
    lateinit var pause: Pause
    var appName = ""
    var step by mutableStateOf(Step.BREATHE)
        private set
    var reason: Reason? = null
        private set
    var code by mutableStateOf("")
        private set
    var wrongCode by mutableStateOf(false)
        private set
    private var deadline = 0L
    private var frozenMs = 0L
    private var answered = false
    private var prompting: CancellationSignal? = null
    private var focus: AudioFocusRequest? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        gate = NightSky.gate(this)
        if (!start(intent)) return
        setContent {
            NightTheme {
                BackHandler { if (step == Step.REASON || step == Step.CODE) keepWaiting() }
                GateScreen(this)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val pkg = intent.getStringExtra("pkg") ?: return
        if (pkg == pause.pkg && !answered) return
        if (!answered) gate.leave(pause, remainingMs())
        setIntent(intent)
        start(intent)
    }

    private fun start(intent: Intent): Boolean {
        val pkg = intent.getStringExtra("pkg")
        if (pkg == null || !gate.shouldPause(pkg)) {
            finish()
            return false
        }
        pause = gate.begin(pkg)
        appName = runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg)
        answered = false
        step = Step.BREATHE
        reason = null
        deadline = SystemClock.elapsedRealtime() + pause.remainingMs
        return true
    }

    override fun onStart() {
        super.onStart()
        if (isFinishing) return
        onScreen = pause.pkg
        // Taking audio focus stops the video or music of the app underneath.
        focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
            .build().also { getSystemService(AudioManager::class.java).requestAudioFocus(it) }
    }

    override fun onStop() {
        super.onStop()
        focus?.let { getSystemService(AudioManager::class.java).abandonAudioFocusRequest(it) }
        focus = null
        if (isChangingConfigurations) return
        onScreen = null
        if (answered || isFinishing) return
        if (step == Step.MOOD) {
            gate.turnBack(pause, null)
            answered = true
        } else {
            gate.leave(pause, remainingMs())
        }
        // The screen-lock check opens its own screen on top; the pause must still be here after it.
        if (prompting == null) finish()
    }

    fun remainingMs() =
        if (step == Step.BREATHE) (deadline - SystemClock.elapsedRealtime()).coerceAtLeast(0) else frozenMs

    fun waited() { if (step == Step.BREATHE) { frozenMs = 0; step = Step.CHOOSE } }

    fun askMood() { frozenMs = remainingMs(); step = Step.MOOD }

    fun turnBack(mood: Mood) {
        if (answered) return
        answered = true
        gate.turnBack(pause, mood)
        startActivity(Phone.homeIntent())
        finish()
    }

    fun goIn() {
        if (answered) return
        answered = true
        gate.goIn(pause)
        leaveForApp()
    }

    /** Skip button: the countdown stands still until the user skips or goes back to waiting. */
    fun startSkip() {
        if (step != Step.BREATHE) return
        frozenMs = remainingMs()
        step = Step.REASON
    }

    fun keepWaiting() {
        prompting?.cancel()
        deadline = SystemClock.elapsedRealtime() + frozenMs
        step = Step.BREATHE
    }

    fun choose(r: Reason) {
        reason = r
        newCode(wrong = false)
        step = Step.CODE
    }

    private fun newCode(wrong: Boolean) {
        code = Rules.newCode()
        wrongCode = wrong
    }

    private fun typed(text: String, pasted: Boolean) {
        if (prompting != null) return
        val state = if (pasted) CodeState.WRONG else Rules.checkCode(code, text)
        when (state) {
            CodeState.TYPING -> Unit
            CodeState.WRONG -> newCode(wrong = true)
            CodeState.DONE -> checkOwner()
        }
    }

    /** A plain EditText, because it lets paste, suggestions and autofill be switched off. */
    fun codeField(c: Context): EditText = object : EditText(c) {
        override fun onTextContextMenuItem(id: Int) = false
        override fun isSuggestionsEnabled() = false
    }.apply {
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
        importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        isLongClickable = false
        customInsertionActionModeCallback = NoMenu
        customSelectionActionModeCallback = NoMenu
        gravity = android.view.Gravity.CENTER
        setTextColor(android.graphics.Color.WHITE)
        hint = getString(R.string.gate_code_hint)
        setHintTextColor(android.graphics.Color.GRAY)
        contentDescription = getString(R.string.gate_code_hint)
        var before = ""
        addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence, start: Int, count: Int, after: Int) { before = s.toString() }
            override fun onTextChanged(s: CharSequence, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: android.text.Editable) {
                if (s.isNotEmpty()) typed(s.toString(), Skipping.isPaste(before, s.toString()))
            }
        })
    }

    private object NoMenu : ActionMode.Callback {
        override fun onCreateActionMode(mode: ActionMode, menu: Menu) = false
        override fun onPrepareActionMode(mode: ActionMode, menu: Menu) = false
        override fun onActionItemClicked(mode: ActionMode, item: MenuItem) = false
        override fun onDestroyActionMode(mode: ActionMode) = Unit
    }

    /** Fingerprint; the screen lock if none is enrolled; nothing if the phone has no lock. */
    private fun checkOwner() {
        val strong = getSystemService(BiometricManager::class.java)
            .canAuthenticate(Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS
        if (!strong && !getSystemService(KeyguardManager::class.java).isDeviceSecure) return skipped()
        val signal = CancellationSignal()
        prompting = signal
        val prompt = BiometricPrompt.Builder(this).setTitle(getString(R.string.gate_fingerprint))
        if (strong) {
            prompt.setAllowedAuthenticators(Authenticators.BIOMETRIC_STRONG)
                .setNegativeButton(getString(R.string.gate_keep_waiting), mainExecutor) { _, _ -> promptEnded(); keepWaiting() }
        } else {
            prompt.setAllowedAuthenticators(Authenticators.DEVICE_CREDENTIAL)
        }
        prompt.build().authenticate(signal, mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                prompting = null
                skipped()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                if (!promptEnded()) return
                keepWaiting()
            }
        })
    }

    /** False when the prompt was already dealt with. */
    private fun promptEnded(): Boolean {
        if (prompting == null) return false
        prompting = null
        // Left the pause while the prompt was up: close it, the next open resumes the wait.
        if (!lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) finish()
        return true
    }

    private fun skipped() {
        if (answered) return
        answered = true
        gate.skip(pause, reason ?: Reason.BORED)
        leaveForApp()
    }

    /** Closes the pause to show the app underneath, and opens it if it did not come back by itself. */
    private fun leaveForApp() {
        val app = applicationContext
        val pkg = pause.pkg
        finish()
        Handler(Looper.getMainLooper()).postDelayed({
            if (WatchService.current != pkg) {
                app.packageManager.getLaunchIntentForPackage(pkg)?.let {
                    app.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
        }, 700)
    }

    fun reducedMotion() = Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
}
