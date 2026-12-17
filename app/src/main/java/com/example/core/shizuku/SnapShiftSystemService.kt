package com.example.core.shizuku

import com.example.core.model.FpsConfidence
import com.example.core.model.FpsSource
import com.example.core.model.ShizukuCapabilities

data class SurfaceDiagnostics(
    val packageName: String,
    val layerName: String?,
    val measuredFps: Float?,
    val frameTimeMs: Float?,
    val jankFramesCount: Int,
    val reliable: Boolean,
    val source: FpsSource = FpsSource.UNAVAILABLE,
    val confidence: FpsConfidence = FpsConfidence.UNAVAILABLE,
    val isStale: Boolean = false,
    val note: String
)

data class BackgroundDiagnostics(
    val activeProcessCount: Int,
    val cachedProcessCount: Int,
    val summary: String
)

data class SupportedSetting(
    val settingId: String,
    val label: String,
    val currentValue: String,
    val allowedValues: List<String>
)

data class OperationResult(
    val success: Boolean,
    val operationId: String,
    val message: String,
    val previousValue: String? = null
)

data class AuditRecord(
    val operationId: String,
    val detail: String,
    val success: Boolean,
    val timestampMs: Long = System.currentTimeMillis()
)

/**
 * Restricted Shizuku system-operation contract.
 * Intentionally omits arbitrary shell execution.
 */
interface SnapShiftSystemService {
    suspend fun getDeviceCapabilities(): ShizukuCapabilities
    suspend fun getSurfaceDiagnostics(packageName: String): SurfaceDiagnostics
    suspend fun inspectBackgroundActivity(): BackgroundDiagnostics
    suspend fun getSupportedSettings(): List<SupportedSetting>
    suspend fun applyApprovedSetting(settingId: String, value: String): OperationResult
    suspend fun restoreTemporarySettings(): List<OperationResult>
}
