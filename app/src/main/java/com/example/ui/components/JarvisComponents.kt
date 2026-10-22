package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.UpiPlatform
import com.example.ui.theme.JarvisAmber
import com.example.ui.theme.JarvisBorder
import com.example.ui.theme.JarvisCardElevated
import com.example.ui.theme.JarvisCardSurface
import com.example.ui.theme.JarvisCoral
import com.example.ui.theme.JarvisCyan
import com.example.ui.theme.JarvisEmerald
import com.example.ui.theme.JarvisInnerSurface
import com.example.ui.theme.JarvisMint
import com.example.ui.theme.JarvisTextPrimary
import com.example.ui.theme.JarvisTextSecondary
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

fun formatInr(amount: Double, showPlus: Boolean = false): String {
    val absVal = kotlin.math.abs(amount).roundToInt()
    val formatted = NumberFormat.getNumberInstance(Locale.forLanguageTag("en-IN")).format(absVal)
    return when {
        amount < 0 -> "−₹$formatted"
        showPlus && amount > 0 -> "+₹$formatted"
        else -> "₹$formatted"
    }
}

fun formatExactDateTime(epochMillis: Long): String {
    if (epochMillis <= 0L) return "Just now"
    val sdf = SimpleDateFormat("dd MMM yyyy • hh:mm a", Locale.ENGLISH)
    return sdf.format(Date(epochMillis))
}

@Composable
fun UpiPlatformBadge(upiApp: String, modifier: Modifier = Modifier) {
    val platform = remember(upiApp) { UpiPlatform.fromLabel(upiApp) }
    val badgeColor = remember(platform) { Color(platform.badgeHex) }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(badgeColor.copy(alpha = 0.11f))
            .border(0.8.dp, badgeColor.copy(alpha = 0.32f), RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 2.5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(5.dp)
                .clip(CircleShape)
                .background(badgeColor)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = upiApp,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = JarvisTextPrimary.copy(alpha = 0.9f)
        )
    }
}

@Composable
fun CrossMarkSubtractedBadge(
    amount: Double,
    modifier: Modifier = Modifier
) {
    val formattedAmount = remember(amount) { formatInr(amount) }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(7.dp))
            .background(JarvisCoral.copy(alpha = 0.12f))
            .border(1.dp, JarvisCoral.copy(alpha = 0.38f), RoundedCornerShape(7.dp))
            .padding(horizontal = 8.dp, vertical = 3.5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Default.Close,
            contentDescription = "Subtracted with Cross Mark",
            tint = JarvisCoral,
            modifier = Modifier.size(13.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = "Subtracted ",
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 10.sp
            ),
            color = JarvisCoral
        )
        Text(
            text = formattedAmount,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                textDecoration = TextDecoration.LineThrough
            ),
            color = JarvisTextPrimary
        )
    }
}

@Composable
fun JarvisSalaryArcGauge(
    monthlySalary: Double,
    remainingSalary: Double,
    totalSpent: Double,
    safeDailySpend: Double,
    netFriendsOweMe: Double,
    unpaidBillsReserve: Double,
    savingsGoal: Double,
    daysLeft: Int,
    modifier: Modifier = Modifier
) {
    val remainingRatio by remember(monthlySalary, totalSpent) {
        derivedStateOf {
            val spendRatio = if (monthlySalary > 0) {
                (totalSpent / monthlySalary).toFloat().coerceIn(0f, 1f)
            } else 0f
            (1f - spendRatio).coerceIn(0f, 1f)
        }
    }

    val gaugeColor by remember(remainingRatio) {
        derivedStateOf {
            when {
                remainingRatio > 0.45f -> JarvisCyan
                remainingRatio > 0.2f -> JarvisAmber
                else -> JarvisCoral
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        JarvisCardElevated.copy(alpha = 0.55f),
                        JarvisCardSurface
                    )
                )
            )
            .border(1.dp, JarvisBorder.copy(alpha = 0.85f), RoundedCornerShape(22.dp))
            .padding(18.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Monthly Salary • ${formatInr(monthlySalary)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = JarvisTextSecondary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "E.D.I.T.H. Balance Overview",
                    style = MaterialTheme.typography.titleMedium,
                    color = JarvisTextPrimary
                )
            }
            Text(
                text = "${(remainingRatio * 100).roundToInt()}% left",
                style = MaterialTheme.typography.labelSmall,
                color = gaugeColor,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(gaugeColor.copy(alpha = 0.12f))
                    .border(1.dp, gaugeColor.copy(alpha = 0.35f), RoundedCornerShape(50))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(128.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val stroke = 10.dp.toPx()
                    val innerStroke = 3.dp.toPx()
                    val pad = stroke / 2f + 4.dp.toPx()
                    val arcSize = Size(size.width - pad * 2, size.height - pad * 2)

                    drawArc(
                        color = JarvisBorder.copy(alpha = 0.65f),
                        startAngle = 135f,
                        sweepAngle = 270f,
                        useCenter = false,
                        topLeft = Offset(pad, pad),
                        size = arcSize,
                        style = Stroke(width = stroke, cap = StrokeCap.Round)
                    )

                    drawArc(
                        color = gaugeColor,
                        startAngle = 135f,
                        sweepAngle = 270f * remainingRatio,
                        useCenter = false,
                        topLeft = Offset(pad, pad),
                        size = arcSize,
                        style = Stroke(width = stroke, cap = StrokeCap.Round)
                    )

                    val innerPad = pad + 13.dp.toPx()
                    val innerSize = Size(size.width - innerPad * 2, size.height - innerPad * 2)
                    drawArc(
                        color = JarvisCyan.copy(alpha = 0.22f),
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = Offset(innerPad, innerPad),
                        size = innerSize,
                        style = Stroke(width = innerStroke)
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "AVAILABLE",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        color = JarvisTextSecondary
                    )
                    Text(
                        text = formatInr(remainingSalary),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp
                        ),
                        color = JarvisTextPrimary
                    )
                    Text(
                        text = "${daysLeft}d left",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = JarvisTextSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TelemetryMetricTile(
                    label = "Total UPI Spent",
                    value = formatInr(totalSpent),
                    valueColor = JarvisCoral
                )
                TelemetryMetricTile(
                    label = "Safe Daily Limit",
                    value = "${formatInr(safeDailySpend)}/day",
                    valueColor = JarvisCyan
                )
                TelemetryMetricTile(
                    label = "Friends Owe Me",
                    value = formatInr(netFriendsOweMe, showPlus = true),
                    valueColor = if (netFriendsOweMe >= 0) JarvisMint else JarvisCoral
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(JarvisInnerSurface)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.TrendingDown,
                    contentDescription = "Bills Reserve",
                    tint = JarvisAmber,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Unpaid Bills: ${formatInr(unpaidBillsReserve)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = JarvisTextSecondary
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.TrendingUp,
                    contentDescription = "Savings Target",
                    tint = JarvisEmerald,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "3000 Lock: ${formatInr(savingsGoal)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = JarvisTextSecondary
                )
            }
        }
    }
}

@Composable
private fun TelemetryMetricTile(
    label: String,
    value: String,
    valueColor: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(JarvisInnerSurface)
            .padding(horizontal = 11.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.sp),
            color = JarvisTextSecondary
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
            color = valueColor
        )
    }
}
