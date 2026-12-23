package com.ningyvu.mteam.ui.screens.setup

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.ningyvu.mteam.data.local.ConfigStore
import com.ningyvu.mteam.data.local.SecureConfigStorage
import com.ningyvu.mteam.data.model.AppConfig
import com.ningyvu.mteam.data.repository.MTeamRepository
import com.ningyvu.mteam.ui.theme.MTeamColors
import com.ningyvu.mteam.util.Formatters
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetupScreen(
    configStore: ConfigStore,
    repository: MTeamRepository,
    isEditMode: Boolean,
    onBack: (() -> Unit)?,
    onSaved: () -> Unit,
) {
    val initial = remember { configStore.currentConfig() }
    var apiKey by remember { mutableStateOf(initial.apiKey) }
    var baseUrl by remember { mutableStateOf(initial.baseUrl) }
    var userAgent by remember { mutableStateOf(initial.userAgent) }
    var showApiKey by remember { mutableStateOf(false) }
    var showAdvanced by remember { mutableStateOf(false) }

    var isTesting by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var successInfo by remember { mutableStateOf<String?>(null) }

    val scope = rememberCoroutineScope()

    fun buildCandidateConfig(): AppConfig = initial.copy(
        apiKey = apiKey.trim(),
        baseUrl = SecureConfigStorage.normalizeBaseUrl(baseUrl),
        userAgent = userAgent.trim().ifBlank { AppConfig.DEFAULT_USER_AGENT },
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (isEditMode) "API 连接配置" else "欢迎使用 M-Team") },
                navigationIcon = {
                    if (isEditMode && onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                ),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Key,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "如何获取 M-Team API Key（存取令牌）",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        )
                    }
                    Text(
                        text = "1. 登录 M-Team 网页版\n" +
                            "2. 进入「控制台」→「实验室」→「存取令牌」\n" +
                            "3. 建立新令牌并粘贴到下方（将使用 Android Keystore 本地加密保存）",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            OutlinedTextField(
                value = apiKey,
                onValueChange = {
                    apiKey = it
                    errorMessage = null
                    successInfo = null
                },
                label = { Text("API Key (x-api-key)") },
                placeholder = { Text("粘贴存取令牌") },
                singleLine = true,
                visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showApiKey = !showApiKey }) {
                        Icon(
                            imageVector = if (showApiKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = if (showApiKey) "隐藏" else "显示",
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = baseUrl,
                onValueChange = {
                    baseUrl = it
                    errorMessage = null
                },
                label = { Text("API 域名") },
                placeholder = { Text(AppConfig.DEFAULT_BASE_URL) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            // Collapsible advanced User-Agent setting
            TextButton(
                onClick = { showAdvanced = !showAdvanced },
                modifier = Modifier.align(Alignment.Start),
            ) {
                Text("高级网络设置（User-Agent）")
                Icon(
                    imageVector = if (showAdvanced) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                )
            }

            AnimatedVisibility(visible = showAdvanced) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = userAgent,
                        onValueChange = { userAgent = it },
                        label = { Text("User-Agent") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    TextButton(
                        onClick = {
                            baseUrl = AppConfig.DEFAULT_BASE_URL
                            userAgent = AppConfig.DEFAULT_USER_AGENT
                        },
                    ) {
                        Text("恢复默认域名与 User-Agent")
                    }
                }
            }

            errorMessage?.let { msg ->
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                    ),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            successInfo?.let { info ->
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MTeamColors.FreeGreen.copy(alpha = 0.14f),
                    ),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = MTeamColors.FreeGreen,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = info,
                            style = MaterialTheme.typography.bodySmall,
                            color = MTeamColors.SeederGreen,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Button(
                onClick = {
                    val candidate = buildCandidateConfig()
                    if (candidate.apiKey.isBlank()) {
                        errorMessage = "请输入 API Key"
                        return@Button
                    }
                    isTesting = true
                    errorMessage = null
                    successInfo = null
                    scope.launch {
                        val result = repository.testConnection(candidate)
                        isTesting = false
                        result.onSuccess { profile ->
                            configStore.saveConfig(candidate)
                            successInfo = "连接成功：${profile.username}（分享率 ${Formatters.formatShareRate(profile.shareRate)}）"
                            onSaved()
                        }.onFailure { err ->
                            errorMessage = err.message ?: "连接测试失败"
                        }
                    }
                },
                enabled = !isTesting,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(12.dp),
            ) {
                if (isTesting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("正在验证连接...")
                } else {
                    Text("测试连接并保存")
                }
            }

            OutlinedButton(
                onClick = {
                    val candidate = buildCandidateConfig()
                    if (candidate.apiKey.isBlank()) {
                        errorMessage = "请输入 API Key"
                        return@OutlinedButton
                    }
                    configStore.saveConfig(candidate)
                    onSaved()
                },
                enabled = !isTesting,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text("跳过验证直接保存")
            }
        }
    }
}
