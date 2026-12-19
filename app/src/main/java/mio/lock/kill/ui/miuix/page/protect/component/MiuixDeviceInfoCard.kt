package mio.lock.kill.ui.miuix.page.protect.component

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.StatFs
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme
import java.util.Locale

@Composable
fun MiuixDeviceInfoCard() {
    val context = LocalContext.current
    var expanded by remember { mutableStateOf(false) }

    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(durationMillis = 300),
        label = "arrow_rotation"
    )

    val deviceInfo = remember { getDeviceInfo(context) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        colors = CardDefaults.defaultColors(color = colorScheme.surfaceContainerHighest),
        insideMargin = PaddingValues(0.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // 头部
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.PhoneAndroid,
                    contentDescription = null,
                    tint = colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("设备信息", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = colorScheme.onSurface)
                    Text(
                        "点击${if (expanded) "收起" else "展开"}详细信息",
                        fontSize = 12.sp,
                        color = colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                }
                Icon(
                    imageVector = Icons.Filled.ExpandMore,
                    contentDescription = null,
                    modifier = Modifier.rotate(rotation),
                    tint = colorScheme.onSurface.copy(alpha = 0.5f)
                )
            }

            // 展开内容
            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 16.dp)
                ) {
                    Divider()
                    
                    MiuixInfoSection("系统信息")
                    MiuixInfoRow("品牌", Build.BRAND)
                    MiuixInfoRow("制造商", Build.MANUFACTURER)
                    MiuixInfoRow("型号", Build.MODEL)
                    MiuixInfoRow("设备代号", Build.DEVICE)
                    MiuixInfoRow("产品名称", Build.PRODUCT)
                    MiuixInfoRow("系统版本", "Android ${Build.VERSION.RELEASE}")
                    MiuixInfoRow("API 级别", "${Build.VERSION.SDK_INT}")
                    MiuixInfoRow("版本代号", Build.VERSION.CODENAME)
                    MiuixInfoRow("构建时间", deviceInfo.buildTime)
                    MiuixInfoRow("安全补丁", Build.VERSION.SECURITY_PATCH)

                    Spacer(Modifier.height(12.dp))
                    
                    MiuixInfoSection("硬件信息")
                    MiuixInfoRow("处理器 (SoC)", Build.HARDWARE)
                    MiuixInfoRow("主板", Build.BOARD)
                    MiuixInfoRow("架构", Build.SUPPORTED_ABIS.joinToString(", "))
                    MiuixInfoRow("屏幕分辨率", deviceInfo.screenResolution)
                    MiuixInfoRow("屏幕密度", deviceInfo.screenDensity)
                    
                    Spacer(Modifier.height(12.dp))
                    
                    MiuixInfoSection("内存与存储")
                    MiuixInfoRow("运行内存 (RAM)", deviceInfo.totalRam)
                    MiuixInfoRow("可用内存", deviceInfo.availableRam)
                    MiuixInfoRow("内部存储", deviceInfo.totalStorage)
                    MiuixInfoRow("可用存储", deviceInfo.availableStorage)

                    Spacer(Modifier.height(12.dp))
                    
                    MiuixInfoSection("电池信息")
                    MiuixInfoRow("电池健康", deviceInfo.batteryHealth)
                    MiuixInfoRow("当前电量", deviceInfo.batteryLevel)
                    MiuixInfoRow("充电状态", deviceInfo.batteryStatus)
                    MiuixInfoRow("电池温度", deviceInfo.batteryTemp)
                    MiuixInfoRow("电池电压", deviceInfo.batteryVoltage)
                }
            }
        }
    }
}

@Composable
private fun Divider() {
    androidx.compose.material3.HorizontalDivider(
        color = colorScheme.onSurface.copy(alpha = 0.1f),
        modifier = Modifier.padding(bottom = 12.dp)
    )
}

@Composable
private fun MiuixInfoSection(title: String) {
    Text(
        text = title,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        color = colorScheme.primary,
        modifier = Modifier.padding(vertical = 6.dp)
    )
}

@Composable
private fun MiuixInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            label, 
            fontSize = 13.sp, 
            color = colorScheme.onSurface.copy(alpha = 0.6f),
            modifier = Modifier.weight(1f)
        )
        Text(
            value, 
            fontSize = 13.sp, 
            fontFamily = FontFamily.Monospace, 
            color = colorScheme.onSurface,
            modifier = Modifier.weight(1.5f),
            textAlign = androidx.compose.ui.text.style.TextAlign.End
        )
    }
}

// ================= 数据提取逻辑复用 =================
private data class DeviceDetails(
    val buildTime: String, val screenResolution: String, val screenDensity: String,
    val totalRam: String, val availableRam: String, val totalStorage: String, val availableStorage: String,
    val batteryHealth: String, val batteryLevel: String, val batteryStatus: String, val batteryTemp: String, val batteryVoltage: String
)

private fun getDeviceInfo(context: Context): DeviceDetails {
    val buildTime = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(java.util.Date(Build.TIME))
    val displayMetrics = context.resources.displayMetrics
    val screenResolution = "${displayMetrics.widthPixels} x ${displayMetrics.heightPixels} px"
    val screenDensity = "${displayMetrics.densityDpi} dpi (${String.format(Locale.US, "%.2f", displayMetrics.density)}x)"
    
    val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    val memoryInfo = ActivityManager.MemoryInfo()
    activityManager.getMemoryInfo(memoryInfo)
    val totalRam = formatSize(memoryInfo.totalMem)
    val availableRam = formatSize(memoryInfo.availMem)

    val statFs = StatFs(android.os.Environment.getDataDirectory().path)
    val totalStorage = formatSize(statFs.blockCountLong * statFs.blockSizeLong)
    val availableStorage = formatSize(statFs.availableBlocksLong * statFs.blockSizeLong)

    val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val health = batteryIntent?.getIntExtra(BatteryManager.EXTRA_HEALTH, -1) ?: -1
    val batteryHealth = when (health) {
        BatteryManager.BATTERY_HEALTH_GOOD -> "良好"
        BatteryManager.BATTERY_HEALTH_OVERHEAT -> "过热"
        BatteryManager.BATTERY_HEALTH_DEAD -> "损坏"
        else -> "未知"
    }
    
    val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
    val batteryLevel = if (level != -1 && scale != -1) "${(level * 100 / scale.toFloat()).toInt()}%" else "未知"

    val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
    val batteryStatus = when (status) {
        BatteryManager.BATTERY_STATUS_CHARGING -> "充电中"
        BatteryManager.BATTERY_STATUS_DISCHARGING -> "放电中"
        BatteryManager.BATTERY_STATUS_FULL -> "已充满"
        else -> "未充电"
    }

    val temp = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1) ?: -1
    val batteryTemp = if (temp != -1) "${temp / 10f} °C" else "未知"

    val voltage = batteryIntent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1) ?: -1
    val batteryVoltage = if (voltage != -1) "${voltage} mV" else "未知"

    return DeviceDetails(buildTime, screenResolution, screenDensity, totalRam, availableRam, totalStorage, availableStorage, batteryHealth, batteryLevel, batteryStatus, batteryTemp, batteryVoltage)
}

private fun formatSize(size: Long): String {
    if (size <= 0) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    val digitGroups = (Math.log10(size.toDouble()) / Math.log10(1024.0)).toInt()
    return String.format(Locale.US, "%.2f %s", size / Math.pow(1024.0, digitGroups.toDouble()), units[digitGroups])
}