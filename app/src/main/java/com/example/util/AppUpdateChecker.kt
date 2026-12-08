package com.example.util

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import com.example.BuildConfig
import com.google.android.gms.tasks.Tasks
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.UpdateAvailability
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.FirebaseRemoteConfigSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Coordinates two-tier app updates:
 * - Soft Update (Google Play available & version >= min_supported_version_code): shows existing AppUpdateBanner.
 * - Selective Force Update (Firebase Remote Config min_supported_version_code > currentVersionCode
 *   AND Google Play confirms a newer build is available on this device): launches native Play Immediate Update
 *   and falls back to a non-dismissible blocking modal if canceled or unavailable.
 * - Offline / fetch failure: fail-open (never blocks the user offline).
 */
object AppUpdateChecker {
    private const val TAG = "AppUpdateChecker"
    private const val PREFS_NAME = "finsay_app_update_prefs"
    private const val KEY_DISMISSED_VERSION_CODE = "dismissed_update_version_code"
    private const val PLAY_STORE_PACKAGE_ID = "com.kynigos.oikonomos"
    private const val REMOTE_CONFIG_FETCH_TIMEOUT_SECONDS = 5L
    private const val REMOTE_CONFIG_RELEASE_INTERVAL_SECONDS = 3600L

    private val remoteConfigInitialized = AtomicBoolean(false)
    private val checkGeneration = AtomicLong(0L)
    private val stateLock = Any()

    @Volatile
    private var immediateFlowInFlight = false

    @Volatile
    private var userCanceledImmediateThisSession = false

    private val _availableVersionCode = MutableStateFlow<Int?>(null)
    val availableVersionCode: StateFlow<Int?> = _availableVersionCode.asStateFlow()

    private val _isUpdateBannerVisible = MutableStateFlow(false)
    val isUpdateBannerVisible: StateFlow<Boolean> = _isUpdateBannerVisible.asStateFlow()

    private val _updateMode = MutableStateFlow(UpdateMode.NONE)
    val updateMode: StateFlow<UpdateMode> = _updateMode.asStateFlow()

    private val _isForceUpdateBlockingVisible = MutableStateFlow(false)
    val isForceUpdateBlockingVisible: StateFlow<Boolean> = _isForceUpdateBlockingVisible.asStateFlow()

    fun checkForUpdate(
        context: Context,
        immediateUpdateLauncher: ActivityResultLauncher<IntentSenderRequest>? = null
    ) {
        val appContext = context.applicationContext
        val generation = checkGeneration.incrementAndGet()

        val appUpdateManager = try {
            AppUpdateManagerFactory.create(appContext)
        } catch (t: Throwable) {
            Log.d(TAG, "Play Store update manager unavailable: ${t.message}")
            applyEvaluatedMode(
                appContext = appContext,
                mode = UpdateMode.NONE,
                playVersionCode = null,
                playUpdateInfo = null,
                appUpdateManager = null,
                launcher = null
            )
            return
        }

        // Shared completion state for the parallel Remote Config + Play Store checks
        var remoteDone = false
        var remoteSucceeded = false
        var minSupportedVersionCode = UpdatePolicyHelper.DEFAULT_MIN_SUPPORTED_VERSION_CODE

        var playDone = false
        var playSucceeded = false
        var playUpdateAvailable = false
        var playVersionCode: Int? = null
        var playUpdateInfo: AppUpdateInfo? = null

        fun tryResolveIfReady() {
            val shouldResolve: Boolean
            val capturedRemoteOk: Boolean
            val capturedMinCode: Long
            val capturedPlayOk: Boolean
            val capturedPlayAvail: Boolean
            val capturedPlayVer: Int?
            val capturedPlayInfo: AppUpdateInfo?

            synchronized(stateLock) {
                if (generation != checkGeneration.get()) return
                shouldResolve = remoteDone && playDone
                capturedRemoteOk = remoteSucceeded
                capturedMinCode = minSupportedVersionCode
                capturedPlayOk = playSucceeded
                capturedPlayAvail = playUpdateAvailable
                capturedPlayVer = playVersionCode
                capturedPlayInfo = playUpdateInfo
            }

            if (!shouldResolve) return

            val mode = UpdatePolicyHelper.evaluateUpdateMode(
                currentVersionCode = BuildConfig.VERSION_CODE,
                minSupportedVersionCode = capturedMinCode,
                isPlayStoreUpdateAvailable = capturedPlayAvail,
                playStoreAvailableVersionCode = capturedPlayVer,
                isOfflineOrFetchFailed = !capturedRemoteOk || !capturedPlayOk
            )

            applyEvaluatedMode(
                appContext = appContext,
                mode = mode,
                playVersionCode = capturedPlayVer,
                playUpdateInfo = capturedPlayInfo,
                appUpdateManager = appUpdateManager,
                launcher = immediateUpdateLauncher
            )
        }

        // 1. Fetch & activate Firebase Remote Config asynchronously (respecting fetch interval & 5s timeout)
        fetchRemoteConfigAsync(
            onResult = { succeeded, minVersion ->
                synchronized(stateLock) {
                    remoteDone = true
                    remoteSucceeded = succeeded
                    minSupportedVersionCode = minVersion
                }
                tryResolveIfReady()
            }
        )

        // 2. Query Google Play AppUpdateManager asynchronously
        try {
            appUpdateManager.appUpdateInfo
                .addOnSuccessListener { info ->
                    try {
                        // Google Play guideline: resume an already-started immediate update on onResume
                        if (info.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS) {
                            _updateMode.value = UpdateMode.FORCE
                            _isUpdateBannerVisible.value = false
                            if (immediateUpdateLauncher != null && !immediateFlowInFlight) {
                                startImmediateUpdateFlow(appUpdateManager, info, immediateUpdateLauncher)
                            } else if (!immediateFlowInFlight) {
                                _isForceUpdateBlockingVisible.value = true
                            }
                            return@addOnSuccessListener
                        }

                        val isAvailable = info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE
                        val remoteVersion = if (isAvailable) info.availableVersionCode() else null
                        synchronized(stateLock) {
                            playDone = true
                            playSucceeded = true
                            playUpdateAvailable = isAvailable
                            playVersionCode = remoteVersion
                            playUpdateInfo = info
                        }
                        tryResolveIfReady()
                    } catch (t: Throwable) {
                        Log.w(TAG, "Error handling appUpdateInfo: ${t.message}")
                        synchronized(stateLock) {
                            playDone = true
                            playSucceeded = false
                        }
                        tryResolveIfReady()
                    }
                }
                .addOnFailureListener { e ->
                    // Expected on offline devices or non-Play-installed local debug builds -> fail-open
                    Log.d(TAG, "Play Store update check skipped/unavailable: ${e.message}")
                    synchronized(stateLock) {
                        playDone = true
                        playSucceeded = false
                    }
                    tryResolveIfReady()
                }
        } catch (t: Throwable) {
            Log.d(TAG, "Play Store update check unavailable: ${t.message}")
            synchronized(stateLock) {
                playDone = true
                playSucceeded = false
            }
            tryResolveIfReady()
        }
    }

    private fun fetchRemoteConfigAsync(
        onResult: (succeeded: Boolean, minSupportedVersionCode: Long) -> Unit
    ) {
        try {
            val remoteConfig = FirebaseRemoteConfig.getInstance()
            val runFetch = {
                try {
                    remoteConfig.fetchAndActivate()
                        .addOnCompleteListener { task ->
                            try {
                                if (task.isSuccessful) {
                                    val minVer = remoteConfig.getLong(
                                        UpdatePolicyHelper.KEY_MIN_SUPPORTED_VERSION_CODE
                                    )
                                    onResult(true, minVer)
                                } else {
                                    Log.d(TAG, "Remote Config fetch failed (fail-open): ${task.exception?.message}")
                                    onResult(false, UpdatePolicyHelper.DEFAULT_MIN_SUPPORTED_VERSION_CODE)
                                }
                            } catch (t: Throwable) {
                                Log.w(TAG, "Remote Config read error (fail-open): ${t.message}")
                                onResult(false, UpdatePolicyHelper.DEFAULT_MIN_SUPPORTED_VERSION_CODE)
                            }
                        }
                } catch (t: Throwable) {
                    Log.w(TAG, "Remote Config fetch error (fail-open): ${t.message}")
                    onResult(false, UpdatePolicyHelper.DEFAULT_MIN_SUPPORTED_VERSION_CODE)
                }
            }

            if (remoteConfigInitialized.compareAndSet(false, true)) {
                val settings = FirebaseRemoteConfigSettings.Builder()
                    .setMinimumFetchIntervalInSeconds(
                        if (BuildConfig.DEBUG) 0L else REMOTE_CONFIG_RELEASE_INTERVAL_SECONDS
                    )
                    .setFetchTimeoutInSeconds(REMOTE_CONFIG_FETCH_TIMEOUT_SECONDS)
                    .build()
                val settingsTask = remoteConfig.setConfigSettingsAsync(settings)
                val defaultsTask = remoteConfig.setDefaultsAsync(
                    mapOf(
                        UpdatePolicyHelper.KEY_MIN_SUPPORTED_VERSION_CODE to
                            UpdatePolicyHelper.DEFAULT_MIN_SUPPORTED_VERSION_CODE
                    )
                )
                Tasks.whenAllComplete(settingsTask, defaultsTask)
                    .addOnCompleteListener { runFetch() }
            } else {
                runFetch()
            }
        } catch (t: Throwable) {
            Log.d(TAG, "Remote Config unavailable (fail-open): ${t.message}")
            onResult(false, UpdatePolicyHelper.DEFAULT_MIN_SUPPORTED_VERSION_CODE)
        }
    }

    private fun applyEvaluatedMode(
        appContext: Context,
        mode: UpdateMode,
        playVersionCode: Int?,
        playUpdateInfo: AppUpdateInfo?,
        appUpdateManager: AppUpdateManager?,
        launcher: ActivityResultLauncher<IntentSenderRequest>?
    ) {
        _updateMode.value = mode

        when (mode) {
            UpdateMode.FORCE -> {
                _availableVersionCode.value = playVersionCode
                _isUpdateBannerVisible.value = false

                val canStartImmediate = !immediateFlowInFlight &&
                    !userCanceledImmediateThisSession &&
                    appUpdateManager != null &&
                    playUpdateInfo != null &&
                    launcher != null &&
                    playUpdateInfo.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE)

                if (canStartImmediate) {
                    startImmediateUpdateFlow(appUpdateManager, playUpdateInfo, launcher)
                } else if (!immediateFlowInFlight) {
                    _isForceUpdateBlockingVisible.value = true
                }
            }

            UpdateMode.SOFT -> {
                _isForceUpdateBlockingVisible.value = false
                userCanceledImmediateThisSession = false
                if (playVersionCode != null && playVersionCode > BuildConfig.VERSION_CODE) {
                    _availableVersionCode.value = playVersionCode
                    val dismissedCode = appContext
                        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                        .getInt(KEY_DISMISSED_VERSION_CODE, -1)
                    _isUpdateBannerVisible.value = (dismissedCode != playVersionCode)
                } else {
                    _availableVersionCode.value = null
                    _isUpdateBannerVisible.value = false
                }
            }

            UpdateMode.NONE -> {
                _availableVersionCode.value = null
                _isUpdateBannerVisible.value = false
                _isForceUpdateBlockingVisible.value = false
                userCanceledImmediateThisSession = false
            }
        }
    }

    private fun startImmediateUpdateFlow(
        appUpdateManager: AppUpdateManager,
        info: AppUpdateInfo,
        launcher: ActivityResultLauncher<IntentSenderRequest>
    ) {
        try {
            val started = appUpdateManager.startUpdateFlowForResult(
                info,
                launcher,
                AppUpdateOptions.newBuilder(AppUpdateType.IMMEDIATE).build()
            )
            if (started) {
                immediateFlowInFlight = true
            } else {
                immediateFlowInFlight = false
                _isForceUpdateBlockingVisible.value = true
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Failed starting immediate Play update flow: ${t.message}")
            immediateFlowInFlight = false
            _isForceUpdateBlockingVisible.value = true
        }
    }

    fun onImmediateUpdateResult(resultCode: Int) {
        immediateFlowInFlight = false
        if (resultCode == Activity.RESULT_OK) {
            _isForceUpdateBlockingVisible.value = false
            userCanceledImmediateThisSession = false
        } else {
            userCanceledImmediateThisSession = true
            if (_updateMode.value == UpdateMode.FORCE) {
                _isForceUpdateBlockingVisible.value = true
            }
        }
    }

    fun dismissUpdateBanner(context: Context) {
        try {
            val versionToDismiss = _availableVersionCode.value
            if (versionToDismiss != null) {
                context.applicationContext
                    .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putInt(KEY_DISMISSED_VERSION_CODE, versionToDismiss)
                    .apply()
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Failed persisting dismissed update version: ${t.message}")
        }
        _isUpdateBannerVisible.value = false
    }

    fun openPlayStoreForUpdate(context: Context) {
        val packageName = PLAY_STORE_PACKAGE_ID
        val marketIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("market://details?id=$packageName")
        ).apply {
            setPackage("com.android.vending")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        try {
            context.startActivity(marketIntent)
        } catch (_: ActivityNotFoundException) {
            openPlayStoreWebFallback(context, packageName)
        } catch (_: Throwable) {
            openPlayStoreWebFallback(context, packageName)
        }
    }

    private fun openPlayStoreWebFallback(context: Context, packageName: String) {
        try {
            val webIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://play.google.com/store/apps/details?id=$packageName")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(webIntent)
        } catch (t: Throwable) {
            Log.w(TAG, "Could not open Play Store page: ${t.message}")
        }
    }
}
