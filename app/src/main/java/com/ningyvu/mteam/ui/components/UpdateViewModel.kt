package com.ningyvu.mteam.ui.components

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.ningyvu.mteam.BuildConfig
import com.ningyvu.mteam.data.local.ConfigStore
import com.ningyvu.mteam.data.model.AppReleaseInfo
import com.ningyvu.mteam.data.remote.AppUpdateService
import com.ningyvu.mteam.data.remote.InstallLaunchResult
import com.ningyvu.mteam.data.remote.UpdateCheckResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class UpdateUiState(
    val isChecking: Boolean = false,
    val availableRelease: AppReleaseInfo? = null,
    val showDialog: Boolean = false,
    val isDownloading: Boolean = false,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val downloadedApkFile: File? = null,
    val needsInstallPermission: Boolean = false,
    val dialogError: String? = null,
    val toastMessage: String? = null,
) {
    val downloadProgress: Float?
        get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else null
}

class UpdateViewModel(
    private val updateService: AppUpdateService,
    private val configStore: ConfigStore,
) : ViewModel() {

    private val _uiState = MutableStateFlow(UpdateUiState())
    val uiState: StateFlow<UpdateUiState> = _uiState.asStateFlow()

    private var hasAutoChecked = false
    private var downloadJob: Job? = null

    fun autoCheckOnce() {
        if (hasAutoChecked) return
        hasAutoChecked = true
        checkForUpdates(manual = false)
    }

    fun checkForUpdates(manual: Boolean) {
        if (_uiState.value.isChecking) return
        val includePrerelease = configStore.currentConfig().includePrerelease

        viewModelScope.launch {
            _uiState.update { it.copy(isChecking = true, dialogError = null) }
            val result = updateService.checkForUpdate(
                currentVersion = BuildConfig.VERSION_NAME,
                includePrerelease = includePrerelease,
            )
            result.onSuccess { checkResult ->
                when (checkResult) {
                    is UpdateCheckResult.UpdateAvailable -> {
                        _uiState.update {
                            it.copy(
                                isChecking = false,
                                availableRelease = checkResult.release,
                                showDialog = true,
                                downloadedApkFile = null,
                                needsInstallPermission = false,
                                dialogError = null,
                            )
                        }
                    }
                    is UpdateCheckResult.UpToDate -> {
                        _uiState.update {
                            it.copy(
                                isChecking = false,
                                availableRelease = null,
                                toastMessage = if (manual) {
                                    val channel = if (includePrerelease) "含 Pre-release" else "仅正式版"
                                    if (checkResult.latestTag == null) {
                                        "暂无可用更新（当前通道：$channel）"
                                    } else {
                                        "当前已是最新版本 v${BuildConfig.VERSION_NAME}（$channel）"
                                    }
                                } else {
                                    null
                                },
                            )
                        }
                    }
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isChecking = false,
                        toastMessage = if (manual) (err.message ?: "检查更新失败") else null,
                    )
                }
            }
        }
    }

    fun startDownloadAndInstall(context: Context) {
        val release = _uiState.value.availableRelease ?: return
        if (_uiState.value.isDownloading) return

        // If already downloaded for this release, trigger install directly
        val existingFile = _uiState.value.downloadedApkFile
        if (existingFile != null && existingFile.exists()) {
            triggerInstall(context, existingFile)
            return
        }

        downloadJob?.cancel()
        downloadJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isDownloading = true,
                    downloadedBytes = 0L,
                    totalBytes = release.apkSizeBytes,
                    dialogError = null,
                    needsInstallPermission = false,
                )
            }
            val result = updateService.downloadApk(
                context = context.applicationContext,
                release = release,
                onProgress = { downloaded, total ->
                    _uiState.update {
                        it.copy(downloadedBytes = downloaded, totalBytes = total)
                    }
                },
            )
            result.onSuccess { file ->
                _uiState.update {
                    it.copy(
                        isDownloading = false,
                        downloadedApkFile = file,
                    )
                }
                triggerInstall(context, file)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isDownloading = false,
                        dialogError = err.message ?: "下载安装包失败",
                    )
                }
            }
        }
    }

    fun retryInstall(context: Context) {
        val file = _uiState.value.downloadedApkFile ?: return
        triggerInstall(context, file)
    }

    fun openInstallPermissionSettings(context: Context) {
        updateService.openUnknownSourcesSettings(context)
    }

    private fun triggerInstall(context: Context, apkFile: File) {
        when (updateService.installApk(context, apkFile)) {
            InstallLaunchResult.LAUNCHED -> {
                _uiState.update { it.copy(needsInstallPermission = false, dialogError = null) }
            }
            InstallLaunchResult.NEEDS_PERMISSION -> {
                _uiState.update {
                    it.copy(
                        needsInstallPermission = true,
                        dialogError = "请先在系统设置中授予「安装未知应用」权限，授权后返回点击「立即安装」。",
                    )
                }
            }
            InstallLaunchResult.FAILED -> {
                _uiState.update {
                    it.copy(dialogError = "无法拉起系统安装器，请尝试在浏览器中打开 Release 页面下载。")
                }
            }
        }
    }

    fun dismissDialog() {
        if (_uiState.value.isDownloading) {
            downloadJob?.cancel()
        }
        _uiState.update {
            it.copy(
                showDialog = false,
                isDownloading = false,
                dialogError = null,
            )
        }
    }

    fun consumeToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    companion object {
        fun factory(
            updateService: AppUpdateService,
            configStore: ConfigStore,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return UpdateViewModel(updateService, configStore) as T
            }
        }
    }
}
