package com.example.core.hardware

import android.app.ActivityManager
import android.app.GameManager
import android.content.Context
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.PerformanceHintManager
import android.view.Display
import com.example.core.model.HardwareProfile
import com.example.core.model.SnapdragonSeries
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLContext
import javax.microedition.khronos.egl.EGLDisplay
import javax.microedition.khronos.opengles.GL10

class HardwareInspector(private val context: Context) {

    @Volatile
    private var cachedGlRenderer: String? = null

    suspend fun inspect(): HardwareProfile = withContext(Dispatchers.IO) {
        val socManufacturer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Build.SOC_MANUFACTURER.takeIf { it.isNotBlank() && it != Build.UNKNOWN } ?: "Unknown"
        } else {
            "Pre-API 31"
        }
        val socModel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Build.SOC_MODEL.takeIf { it.isNotBlank() && it != Build.UNKNOWN } ?: Build.HARDWARE
        } else {
            Build.HARDWARE
        }

        val cpuInfoText = readCpuInfoSummary()
        val combinedSignature = "$socManufacturer $socModel ${Build.HARDWARE} ${Build.BOARD} $cpuInfoText".lowercase()
        val glRenderer = cachedGlRenderer ?: queryGlRenderer().also { cachedGlRenderer = it }

        val isAdreno = glRenderer.contains("adreno", ignoreCase = true)
        val isQualcomm = combinedSignature.contains("qualcomm") ||
            combinedSignature.contains("qcom") ||
            combinedSignature.contains("snapdragon") ||
            Regex("\\bsm\\d{4}\\b").containsMatchIn(combinedSignature) ||
            Regex("\\bsd\\w*\\b").containsMatchIn(combinedSignature) ||
            isAdreno

        val series = classifySnapdragonSeries(socModel, combinedSignature, isQualcomm)

        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        activityManager?.getMemoryInfo(memInfo)
        val totalRamMb = memInfo.totalMem / (1024L * 1024L)
        val availRamMb = memInfo.availMem / (1024L * 1024L)

        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val cpuFreqs = readCpuFrequenciesMhz(cores)

        val displayManager = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        val defaultDisplay = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)
        val supportedRates = defaultDisplay?.supportedModes
            ?.map { it.refreshRate.toInt() }
            ?.distinct()
            ?.sorted()
            ?: listOf(60)
        val currentRate = defaultDisplay?.mode?.refreshRate?.toInt() ?: 60

        val adpfSupported = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(PerformanceHintManager::class.java) != null
        } else false

        val gameMgrSupported = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(GameManager::class.java) != null
        } else false

        HardwareProfile(
            isSnapdragon = isQualcomm,
            series = series,
            socManufacturer = socManufacturer,
            socModel = socModel,
            hardwareBoard = Build.HARDWARE,
            deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
            androidVersionLabel = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            apiLevel = Build.VERSION.SDK_INT,
            isAndroid12Plus = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
            adrenoGpu = glRenderer,
            isAdrenoDetected = isAdreno,
            cpuCores = cores,
            cpuArchitecture = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a",
            cpuFrequenciesMhz = cpuFreqs,
            totalRamMb = totalRamMb,
            availableRamMb = availRamMb,
            supportedRefreshRatesHz = supportedRates,
            currentRefreshRateHz = currentRate,
            adpfPerformanceHintSupported = adpfSupported,
            gameManagerSupported = gameMgrSupported
        )
    }

    private fun classifySnapdragonSeries(
        socModel: String,
        combined: String,
        isQualcomm: Boolean
    ): SnapdragonSeries {
        if (!isQualcomm) return SnapdragonSeries.NON_SNAPDRAGON
        val upper = socModel.uppercase()
        return when {
            upper.startsWith("SM8") || upper.contains("8 GEN") || upper.contains("8 ELITE") ||
                upper.contains("888") || upper.contains("865") || upper.contains("870") -> SnapdragonSeries.SERIES_8
            upper.startsWith("SM7") || upper.contains("7 GEN") || upper.contains("7+") ||
                upper.contains("778") || upper.contains("750") -> SnapdragonSeries.SERIES_7
            upper.startsWith("SM6") || upper.contains("6 GEN") || upper.contains("695") ||
                upper.contains("680") -> SnapdragonSeries.SERIES_6
            upper.startsWith("SM4") || upper.contains("4 GEN") || upper.contains("480") -> SnapdragonSeries.SERIES_4
            combined.contains("qcom") || combined.contains("qualcomm") -> SnapdragonSeries.OTHER_QUALCOMM
            else -> SnapdragonSeries.OTHER_QUALCOMM
        }
    }

    private fun readCpuInfoSummary(): String {
        return try {
            File("/proc/cpuinfo").takeIf { it.canRead() }
                ?.readLines()
                ?.filter { it.startsWith("Hardware", ignoreCase = true) || it.startsWith("Processor", ignoreCase = true) }
                ?.joinToString(" ")
                .orEmpty()
        } catch (_: Exception) {
            ""
        }
    }

    private fun readCpuFrequenciesMhz(cores: Int): List<Int> {
        return (0 until cores.coerceAtMost(8)).mapNotNull { idx ->
            try {
                val file = File("/sys/devices/system/cpu/cpu$idx/cpufreq/scaling_cur_freq")
                if (file.canRead()) {
                    val khz = file.readText().trim().toIntOrNull()
                    khz?.let { it / 1000 }
                } else null
            } catch (_: Exception) {
                null
            }
        }
    }

    private fun queryGlRenderer(): String {
        return try {
            val egl = EGLContext.getEGL() as EGL10
            val display = egl.eglGetDisplay(EGL10.EGL_DEFAULT_DISPLAY)
            if (display === EGL10.EGL_NO_DISPLAY) return "GPU Unavailable"
            val version = IntArray(2)
            if (!egl.eglInitialize(display, version)) return "GPU Unavailable"
            val configSpec = intArrayOf(
                EGL10.EGL_RENDERABLE_TYPE, 4,
                EGL10.EGL_SURFACE_TYPE, EGL10.EGL_PBUFFER_BIT,
                EGL10.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfigs = IntArray(1)
            egl.eglChooseConfig(display, configSpec, configs, 1, numConfigs)
            val config = configs[0] ?: run {
                egl.eglTerminate(display)
                return "GPU Unavailable"
            }
            val ctxAttr = intArrayOf(0x3098, 2, EGL10.EGL_NONE)
            val context = egl.eglCreateContext(display, config, EGL10.EGL_NO_CONTEXT, ctxAttr)
            val surfAttr = intArrayOf(EGL10.EGL_WIDTH, 1, EGL10.EGL_HEIGHT, 1, EGL10.EGL_NONE)
            val surface = egl.eglCreatePbufferSurface(display, config, surfAttr)
            egl.eglMakeCurrent(display, surface, surface, context)
            val gl = context.gl as? GL10
            val renderer = gl?.glGetString(GL10.GL_RENDERER)?.takeIf { it.isNotBlank() } ?: "GPU Unavailable"
            egl.eglMakeCurrent(display, EGL10.EGL_NO_SURFACE, EGL10.EGL_NO_SURFACE, EGL10.EGL_NO_CONTEXT)
            egl.eglDestroySurface(display, surface)
            egl.eglDestroyContext(display, context)
            egl.eglTerminate(display)
            renderer
        } catch (_: Exception) {
            "GPU Unavailable"
        }
    }
}
