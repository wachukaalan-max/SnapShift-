package com.example.core.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import android.os.Parcel
import com.example.core.model.ShizukuCapabilities
import com.example.core.model.ShizukuConnectionState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

class ShizukuManager(private val context: Context) : SnapShiftSystemService {

    private val _connectionState = MutableStateFlow(ShizukuConnectionState.NOT_INSTALLED)
    val connectionState: StateFlow<ShizukuConnectionState> = _connectionState.asStateFlow()

    private val _capabilities = MutableStateFlow(ShizukuCapabilities())
    val capabilities: StateFlow<ShizukuCapabilities> = _capabilities.asStateFlow()

    private val _auditLog = MutableStateFlow<List<AuditRecord>>(emptyList())
    val auditLog: StateFlow<List<AuditRecord>> = _auditLog.asStateFlow()

    @Volatile
    private var remoteBinder: IBinder? = null

    private val userServiceArgs by lazy {
        Shizuku.UserServiceArgs(
            ComponentName(context.packageName, SnapShiftUserService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix("shizuku_service")
            .debuggable(false)
            .version(1)
    }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            remoteBinder = service
            _connectionState.value = ShizukuConnectionState.CONNECTED
            recordAudit("shizuku.bind", "Connected to SnapShiftUserService", true)
            refreshCapabilitiesSync()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            remoteBinder = null
            _capabilities.value = ShizukuCapabilities(statusDetail = "Shizuku disconnected; standard mode active")
            _connectionState.value = ShizukuConnectionState.DISCONNECTED
            recordAudit("shizuku.disconnect", "UserService disconnected; fell back to standard mode", false)
        }
    }

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        refreshStatus()
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        remoteBinder = null
        _capabilities.value = ShizukuCapabilities(statusDetail = "Shizuku service stopped; standard mode active")
        _connectionState.value = ShizukuConnectionState.DISCONNECTED
        recordAudit("shizuku.dead", "Shizuku binder died", false)
    }

    private val permissionListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (requestCode == SHIZUKU_PERMISSION_CODE) {
            if (grantResult == PackageManager.PERMISSION_GRANTED) {
                _connectionState.value = ShizukuConnectionState.AUTHORIZED
                recordAudit("shizuku.auth", "User granted Shizuku permission", true)
                bindUserService()
            } else {
                _connectionState.value = ShizukuConnectionState.RUNNING_UNAUTHORIZED
                recordAudit("shizuku.auth", "User denied Shizuku permission", false)
            }
        }
    }

    init {
        try {
            Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
            Shizuku.addBinderDeadListener(binderDeadListener)
            Shizuku.addRequestPermissionResultListener(permissionListener)
        } catch (_: Exception) {
            // Safe fallback if Shizuku IPC isn't initialized in unit tests
        }
        refreshStatus()
    }

    fun refreshStatus() {
        val installed = isShizukuInstalled()
        if (!installed) {
            remoteBinder = null
            _connectionState.value = ShizukuConnectionState.NOT_INSTALLED
            _capabilities.value = ShizukuCapabilities(statusDetail = "Shizuku not installed (standard mode active)")
            return
        }
        val running = try {
            Shizuku.pingBinder()
        } catch (_: Exception) {
            false
        }
        if (!running) {
            remoteBinder = null
            _connectionState.value = ShizukuConnectionState.INSTALLED_NOT_RUNNING
            _capabilities.value = ShizukuCapabilities(statusDetail = "Shizuku installed but not running")
            return
        }
        val authorized = try {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (_: Exception) {
            false
        }
        if (!authorized) {
            _connectionState.value = ShizukuConnectionState.RUNNING_UNAUTHORIZED
            _capabilities.value = ShizukuCapabilities(statusDetail = "Shizuku running; awaiting authorization")
            return
        }
        if (remoteBinder?.isBinderAlive == true) {
            _connectionState.value = ShizukuConnectionState.CONNECTED
        } else {
            _connectionState.value = ShizukuConnectionState.AUTHORIZED
            bindUserService()
        }
    }

    fun requestAuthorization() {
        try {
            if (!isShizukuInstalled()) {
                _connectionState.value = ShizukuConnectionState.NOT_INSTALLED
                return
            }
            if (!Shizuku.pingBinder()) {
                _connectionState.value = ShizukuConnectionState.INSTALLED_NOT_RUNNING
                return
            }
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                _connectionState.value = ShizukuConnectionState.AUTHORIZED
                bindUserService()
            } else {
                Shizuku.requestPermission(SHIZUKU_PERMISSION_CODE)
            }
        } catch (e: Exception) {
            recordAudit("shizuku.request", "Authorization request error: ${e.message}", false)
        }
    }

    fun bindUserService() {
        try {
            if (Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                Shizuku.bindUserService(userServiceArgs, serviceConnection)
            }
        } catch (e: Exception) {
            recordAudit("shizuku.bind", "Bind failed: ${e.message}", false)
        }
    }

    fun unbindUserService() {
        try {
            Shizuku.unbindUserService(userServiceArgs, serviceConnection, true)
        } catch (_: Exception) {
        } finally {
            remoteBinder = null
            refreshStatus()
        }
    }

    private fun refreshCapabilitiesSync() {
        val binder = remoteBinder ?: return
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            data.writeInterfaceToken(SnapShiftUserService.DESCRIPTOR)
            binder.transact(SnapShiftUserService.OP_GET_CAPABILITIES, data, reply, 0)
            reply.readException()
            val sysInfo = reply.readInt() == 1
            val sf = reply.readInt() == 1
            val bg = reply.readInt() == 1
            val settings = reply.readInt() == 1
            _capabilities.value = ShizukuCapabilities(
                systemInformation = sysInfo,
                surfaceFlingerStats = sf,
                backgroundInspection = bg,
                displaySettings = settings,
                cpuFrequencyControl = false,
                gpuFrequencyControl = false,
                thermalOverride = false,
                statusDetail = "Connected via Shizuku UserService (shell capabilities verified)"
            )
            recordAudit("shizuku.capabilities", "Verified SurfaceFlinger=$sf, Background=$bg, Settings=$settings", true)
        } catch (e: Exception) {
            recordAudit("shizuku.capabilities", "Capability check failed: ${e.message}", false)
        } finally {
            data.recycle()
            reply.recycle()
        }
    }

    override suspend fun getDeviceCapabilities(): ShizukuCapabilities = withContext(Dispatchers.IO) {
        refreshCapabilitiesSync()
        _capabilities.value
    }

    override suspend fun getSurfaceDiagnostics(packageName: String): SurfaceDiagnostics = withContext(Dispatchers.IO) {
        val binder = remoteBinder ?: return@withContext SurfaceDiagnostics(
            packageName = packageName,
            layerName = null,
            measuredFps = null,
            frameTimeMs = null,
            jankFramesCount = 0,
            reliable = false,
            source = com.example.core.model.FpsSource.UNAVAILABLE,
            confidence = com.example.core.model.FpsConfidence.UNAVAILABLE,
            isStale = true,
            note = "FPS unavailable: Shizuku not connected"
        )
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            data.writeInterfaceToken(SnapShiftUserService.DESCRIPTOR)
            data.writeString(packageName)
            binder.transact(SnapShiftUserService.OP_GET_SURFACE_DIAGNOSTICS, data, reply, 0)
            reply.readException()
            val reliable = reply.readInt() == 1
            val layer = reply.readString()?.takeIf { it.isNotBlank() }
            val fps = reply.readFloat().takeIf { it > 0f }
            val frameMs = reply.readFloat().takeIf { it > 0f }
            val jank = reply.readInt()
            val sourceName = reply.readString().orEmpty()
            val confName = reply.readString().orEmpty()
            val isStale = reply.readInt() == 1
            val note = reply.readString().orEmpty()
            val source = runCatching { com.example.core.model.FpsSource.valueOf(sourceName) }
                .getOrDefault(com.example.core.model.FpsSource.UNAVAILABLE)
            val confidence = runCatching { com.example.core.model.FpsConfidence.valueOf(confName) }
                .getOrDefault(com.example.core.model.FpsConfidence.UNAVAILABLE)
            SurfaceDiagnostics(packageName, layer, fps, frameMs, jank, reliable, source, confidence, isStale, note)
        } catch (e: Exception) {
            SurfaceDiagnostics(
                packageName = packageName,
                layerName = null,
                measuredFps = null,
                frameTimeMs = null,
                jankFramesCount = 0,
                reliable = false,
                source = com.example.core.model.FpsSource.UNAVAILABLE,
                confidence = com.example.core.model.FpsConfidence.UNAVAILABLE,
                isStale = true,
                note = "FPS unavailable: ${e.message ?: "diagnostics error"}"
            )
        } finally {
            data.recycle()
            reply.recycle()
        }
    }

    override suspend fun inspectBackgroundActivity(): BackgroundDiagnostics = withContext(Dispatchers.IO) {
        val binder = remoteBinder ?: return@withContext BackgroundDiagnostics(
            0, 0, "Shizuku required for process-level LRU inspection"
        )
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            data.writeInterfaceToken(SnapShiftUserService.DESCRIPTOR)
            binder.transact(SnapShiftUserService.OP_INSPECT_BACKGROUND, data, reply, 0)
            reply.readException()
            val ok = reply.readInt() == 1
            val total = reply.readInt()
            val cached = reply.readInt()
            val summary = reply.readString().orEmpty()
            recordAudit("shizuku.bg_inspect", summary, ok)
            BackgroundDiagnostics(total, cached, summary)
        } catch (e: Exception) {
            BackgroundDiagnostics(0, 0, "Background inspection failed: ${e.message}")
        } finally {
            data.recycle()
            reply.recycle()
        }
    }

    override suspend fun getSupportedSettings(): List<SupportedSetting> = withContext(Dispatchers.IO) {
        val binder = remoteBinder ?: return@withContext emptyList()
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            data.writeInterfaceToken(SnapShiftUserService.DESCRIPTOR)
            binder.transact(SnapShiftUserService.OP_GET_SCREEN_TIMEOUT, data, reply, 0)
            reply.readException()
            val ok = reply.readInt() == 1
            val current = reply.readString().orEmpty()
            if (ok) {
                listOf(
                    SupportedSetting(
                        settingId = SnapShiftUserService.SETTING_SCREEN_TIMEOUT,
                        label = "Gaming Screen Timeout",
                        currentValue = current,
                        allowedValues = listOf("60000", "120000", "300000", "600000")
                    )
                )
            } else emptyList()
        } catch (_: Exception) {
            emptyList()
        } finally {
            data.recycle()
            reply.recycle()
        }
    }

    override suspend fun applyApprovedSetting(settingId: String, value: String): OperationResult = withContext(Dispatchers.IO) {
        val binder = remoteBinder ?: return@withContext OperationResult(
            false, settingId, "Shizuku not connected"
        )
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            data.writeInterfaceToken(SnapShiftUserService.DESCRIPTOR)
            data.writeString(settingId)
            data.writeString(value)
            binder.transact(SnapShiftUserService.OP_APPLY_SETTING, data, reply, 0)
            reply.readException()
            val ok = reply.readInt() == 1
            val msg = reply.readString().orEmpty()
            val prev = reply.readString()?.takeIf { it.isNotBlank() }
            recordAudit(settingId, msg, ok)
            OperationResult(ok, settingId, msg, prev)
        } catch (e: Exception) {
            OperationResult(false, settingId, "Error: ${e.message}")
        } finally {
            data.recycle()
            reply.recycle()
        }
    }

    override suspend fun restoreTemporarySettings(): List<OperationResult> = withContext(Dispatchers.IO) {
        val binder = remoteBinder ?: return@withContext emptyList()
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            data.writeInterfaceToken(SnapShiftUserService.DESCRIPTOR)
            binder.transact(SnapShiftUserService.OP_RESTORE_SETTINGS, data, reply, 0)
            reply.readException()
            val count = reply.readInt()
            val msg = "Restored $count temporary system setting(s)"
            recordAudit("shizuku.restore", msg, true)
            listOf(OperationResult(true, "shizuku.restore", msg))
        } catch (e: Exception) {
            listOf(OperationResult(false, "shizuku.restore", "Restore failed: ${e.message}"))
        } finally {
            data.recycle()
            reply.recycle()
        }
    }

    private fun isShizukuInstalled(): Boolean {
        return try {
            context.packageManager.getPackageInfo("moe.shizuku.privileged.api", 0)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun recordAudit(operationId: String, detail: String, success: Boolean) {
        val next = (listOf(AuditRecord(operationId, detail, success)) + _auditLog.value).take(20)
        _auditLog.value = next
    }

    fun cleanup() {
        try {
            Shizuku.removeBinderReceivedListener(binderReceivedListener)
            Shizuku.removeBinderDeadListener(binderDeadListener)
            Shizuku.removeRequestPermissionResultListener(permissionListener)
        } catch (_: Exception) {
        }
    }

    companion object {
        private const val SHIZUKU_PERMISSION_CODE = 4201
    }
}
