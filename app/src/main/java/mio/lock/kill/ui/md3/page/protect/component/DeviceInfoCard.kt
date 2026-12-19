package mio.lock.kill.ui.md3.page.protect.component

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

@Composable
fun DeviceInfoCard() {
    val context = LocalContext.current
    var expanded by remember { mutableStateOf(false) }
    
    // 旋转动画
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(durationMillis = 300),
        label = "arrow_rotation"
    )

    // 获取设备信息
    val deviceInfo = remember { getDeviceInfo(context) }

    Card(
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // 头部（点击折叠/展开）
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
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("设备信息", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(
                        "点击${if (expanded) "收起" else "展开"}详细信息",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = Icons.Filled.ExpandMore,
                    contentDescription = if (expanded) "收起" else "展开",
                    modifier = Modifier.rotate(rotation),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // 展开的详细信息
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
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(bottom = 12.dp))
                    
                    // 设备与系统
                    DeviceInfoSection("系统信息")
                    DeviceInfoRow("品牌", Build.BRAND)
                    DeviceInfoRow("制造商", Build.MANUFACTURER)
                    DeviceInfoRow("型号", Build.MODEL)
                    DeviceInfoRow("设备代号", Build.DEVICE)
                    DeviceInfoRow("产品名称", Build.PRODUCT)
                    DeviceInfoRow("系统版本", "Android ${Build.VERSION.RELEASE}")
                    DeviceInfoRow("API 级别", "${Build.VERSION.SDK_INT}")
                    DeviceInfoRow("版本代号", Build.VERSION.CODENAME)
                    DeviceInfoRow("构建时间", deviceInfo.buildTime)
                    DeviceInfoRow("安全补丁", Build.VERSION.SECURITY_PATCH)

                    Spacer(Modifier.height(12.dp))
                    
                    // 硬件信息
                    DeviceInfoSection("硬件信息")
                    DeviceInfoRow("处理器 (SoC)", Build.HARDWARE)
                    DeviceInfoRow("主板", Build.BOARD)
                    DeviceInfoRow("架构", Build.SUPPORTED_ABIS.joinToString(", "))
                    DeviceInfoRow("屏幕分辨率", deviceInfo.screenResolution)
                    DeviceInfoRow("屏幕密度", deviceInfo.screenDensity)
                    
                    Spacer(Modifier.height(12.dp))
                    
                    // 内存与存储
                    DeviceInfoSection("内存与存储")
                    DeviceInfoRow("运行内存 (RAM)", deviceInfo.totalRam)
                    DeviceInfoRow("可用内存", deviceInfo.availableRam)
                    DeviceInfoRow("内部存储", deviceInfo.totalStorage)
                    DeviceInfoRow("可用存储", deviceInfo.availableStorage)

                    Spacer(Modifier.height(12.dp))
                    
                    // 电池信息
                    DeviceInfoSection("电池信息")
                    DeviceInfoRow("电池健康", deviceInfo.batteryHealth)
                    DeviceInfoRow("电池容量", deviceInfo.batteryCapacity)
                    DeviceInfoRow("当前电量", deviceInfo.batteryLevel)
                    DeviceInfoRow("充电状态", deviceInfo.batteryStatus)
                    DeviceInfoRow("电池温度", deviceInfo.batteryTemp)
                    DeviceInfoRow("电池电压", deviceInfo.batteryVoltage)
                }
            }
        }
    }
}

@Composable
private fun DeviceInfoSection(title: String) {
    Text(
        text = title,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(vertical = 6.dp)
    )
}

@Composable
private fun DeviceInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            label, 
            fontSize = 13.sp, 
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Text(
            value, 
            fontSize = 13.sp, 
            fontFamily = FontFamily.Monospace, 
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1.5f),
            textAlign = androidx.compose.ui.text.style.TextAlign.End
        )
    }
}

// ================= 数据获取逻辑 =================

data class DeviceDetails(
    val buildTime: String,
    val screenResolution: String,
    val screenDensity: String,
    val totalRam: String,
    val availableRam: String,
    val totalStorage: String,
    val availableStorage: String,
    val batteryHealth: String,
    val batteryCapacity: String,
    val batteryLevel: String,
    val batteryStatus: String,
    val batteryTemp: String,
    val batteryVoltage: String
)

private fun getDeviceInfo(context: Context): DeviceDetails {
    // 1. 构建时间
    val buildTime = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
        .format(java.util.Date(Build.TIME))

    // 2. 屏幕信息
    val displayMetrics = context.resources.displayMetrics
    val screenResolution = "${displayMetrics.widthPixels} x ${displayMetrics.heightPixels} px"
    val screenDensity = "${displayMetrics.densityDpi} dpi (${String.format(Locale.US, "%.2f", displayMetrics.density)}x)"

    // 3. 内存信息 (RAM)
    val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    val memoryInfo = ActivityManager.MemoryInfo()
    activityManager.getMemoryInfo(memoryInfo)
    val totalRam = formatSize(memoryInfo.totalMem)
    val availableRam = formatSize(memoryInfo.availMem)

    // 4. 存储信息 (内部)
    val statFs = StatFs(android.os.Environment.getDataDirectory().path)
    val totalStorage = formatSize(statFs.blockCountLong * statFs.blockSizeLong)
    val availableStorage = formatSize(statFs.availableBlocksLong * statFs.blockSizeLong)

    // 5. 电池信息
    val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val health = batteryIntent?.getIntExtra(BatteryManager.EXTRA_HEALTH, -1) ?: -1
    val batteryHealth = when (health) {
        BatteryManager.BATTERY_HEALTH_GOOD -> "良好"
        BatteryManager.BATTERY_HEALTH_OVERHEAT -> "过热"
        BatteryManager.BATTERY_HEALTH_DEAD -> "损坏"
        BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "过压"
        BatteryManager.BATTERY_HEALTH_COLD -> "过冷"
        else -> "未知"
    }
    
    // 估算电池容量 (mAh)
    val batteryCapacityObj = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
    // 注意：不同厂商的电池容量读取差异很大，这里用反射或标准 API 可能不准，仅作参考展示
    val batteryCapacity = "未知" // 通常需要读取 /sys/class/power_supply/battery/charge_full

    val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
    val batteryLevel = if (level != -1 && scale != -1) {
        "${(level * 100 / scale.toFloat()).toInt()}%"
    } else "未知"

    val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
    val batteryStatus = when (status) {
        BatteryManager.BATTERY_STATUS_CHARGING -> "充电中"
        BatteryManager.BATTERY_STATUS_DISCHARGING -> "放电中"
        BatteryManager.BATTERY_STATUS_FULL -> "已充满"
        BatteryManager.BATTERY_STATUS_NOT_CHARGING -> "未充电"
        else -> "未知"
    }

    val temp = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1) ?: -1
    val batteryTemp = if (temp != -1) "${temp / 10f} °C" else "未知"

    val voltage = batteryIntent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1) ?: -1
    val batteryVoltage = if (voltage != -1) "${voltage} mV" else "未知"

    return DeviceDetails(
        buildTime = buildTime,
        screenResolution = screenResolution,
        screenDensity = screenDensity,
        totalRam = totalRam,
        availableRam = availableRam,
        totalStorage = totalStorage,
        availableStorage = availableStorage,
        batteryHealth = batteryHealth,
        batteryCapacity = batteryCapacity,
        batteryLevel = batteryLevel,
        batteryStatus = batteryStatus,
        batteryTemp = batteryTemp,
        batteryVoltage = batteryVoltage
    )
}

private fun formatSize(size: Long): String {
    if (size <= 0) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    val digitGroups = (Math.log10(size.toDouble()) / Math.log10(1024.0)).toInt()
    return String.format(Locale.US, "%.2f %s", size / Math.pow(1024.0, digitGroups.toDouble()), units[digitGroups])
}