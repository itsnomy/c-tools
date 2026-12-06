package com.ctools.itsnomy.calendar

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.chrono.HijrahChronology
import java.time.chrono.HijrahDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoField
import java.util.Locale
import java.util.TimeZone

private enum class CalendarMode {
    SOLAR, ISLAMIC
}

private data class DayCell(
    val solar: LocalDate,
    val hijri: HijrahDate,
    val isCurrentMonth: Boolean
)

private val HIJRI_MONTH_NAMES = listOf(
    "Muharram",
    "Safar",
    "Rabi' al-Awwal",
    "Rabi' al-Thani",
    "Jumada al-Ula",
    "Jumada al-Akhirah",
    "Rajab",
    "Sha'ban",
    "Ramadan",
    "Shawwal",
    "Dhu al-Qi'dah",
    "Dhu al-Hijjah"
)

private fun hijriMonthName(month: Int): String =
    HIJRI_MONTH_NAMES.getOrElse(month - 1) { "Month $month" }

private fun lunarPhaseLabel(hijriDay: Int): String = when (hijriDay) {
    1 -> "New Moon"
    in 2..6 -> "Waxing Crescent"
    in 7..9 -> "First Quarter"
    in 10..13 -> "Waxing Gibbous"
    in 14..16 -> "Full Moon"
    in 17..21 -> "Waning Gibbous"
    in 22..24 -> "Last Quarter"
    else -> "Waning Crescent"
}

private fun notableIslamicEvent(hMonth: Int, hDay: Int): String? = when {
    hMonth == 1 && hDay == 1 -> "Islamic New Year (1 Muharram)"
    hMonth == 1 && hDay == 10 -> "Day of Ashura"
    hMonth == 3 && hDay == 12 -> "Mawlid al-Nabi"
    hMonth == 7 && hDay == 27 -> "Isra' and Mi'raj"
    hMonth == 8 && hDay == 15 -> "Mid-Sha'ban"
    hMonth == 9 && hDay == 1 -> "Start of Ramadan"
    hMonth == 9 && hDay == 27 -> "Laylat al-Qadr (observed)"
    hMonth == 10 && hDay == 1 -> "Eid al-Fitr"
    hMonth == 12 && hDay == 9 -> "Day of Arafah"
    hMonth == 12 && hDay == 10 -> "Eid al-Adha"
    hDay in 13..15 -> "Ayyam al-Bid (White Days)"
    else -> null
}

private data class HijriRegion(
    val id: String,
    val label: String,
    val defaultOffsetDays: Int
)

private val HIJRI_REGIONS = listOf(
    HijriRegion("pk", "Pakistan (Ruet-e-Hilal)", -1),
    HijriRegion("in_bd", "India / Bangladesh", -1),
    HijriRegion("sa", "Saudi Arabia (Umm al-Qura)", 0),
    HijriRegion("ma", "Morocco / West Africa", -1),
    HijriRegion("tr", "Turkey / Europe", 0)
)

private const val CAL_PREFS = "c_tools_calendar_prefs"
private const val KEY_REGION_ID = "hijri_region_id"
private const val KEY_OFFSET_DAYS = "hijri_offset_days"

private fun detectDefaultRegion(): HijriRegion {
    val tz = TimeZone.getDefault().id
    return when {
        tz == "Asia/Karachi" -> HIJRI_REGIONS[0]
        tz == "Asia/Kolkata" || tz == "Asia/Calcutta" || tz == "Asia/Dhaka" -> HIJRI_REGIONS[1]
        tz == "Africa/Casablanca" -> HIJRI_REGIONS[3]
        tz == "Europe/Istanbul" -> HIJRI_REGIONS[4]
        else -> HIJRI_REGIONS[0] // Default to Pakistan (-1d) or Umm al-Qura if Saudi
    }
}

private fun hijriFromSolar(solar: LocalDate, offsetDays: Int): HijrahDate =
    HijrahDate.from(solar.plusDays(offsetDays.toLong()))

private fun solarFromHijri(hijri: HijrahDate, offsetDays: Int): LocalDate =
    LocalDate.from(hijri).minusDays(offsetDays.toLong())

@Composable
fun CalendarScreen(dataVersion: Int = 0) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(CAL_PREFS, Context.MODE_PRIVATE) }
    val detectedDefault = remember { detectDefaultRegion() }

    var selectedRegionId by remember {
        mutableStateOf(prefs.getString(KEY_REGION_ID, detectedDefault.id) ?: detectedDefault.id)
    }
    var hijriOffsetDays by remember {
        mutableStateOf(prefs.getInt(KEY_OFFSET_DAYS, detectedDefault.defaultOffsetDays))
    }
    LaunchedEffect(dataVersion) {
        selectedRegionId = prefs.getString(KEY_REGION_ID, detectedDefault.id) ?: detectedDefault.id
        hijriOffsetDays = prefs.getInt(KEY_OFFSET_DAYS, detectedDefault.defaultOffsetDays)
    }
    var showRegionDialog by remember { mutableStateOf(false) }

    val todaySolar = remember { LocalDate.now() }
    val todayHijri = remember(todaySolar, hijriOffsetDays) {
        hijriFromSolar(todaySolar, hijriOffsetDays)
    }

    var mode by remember { mutableStateOf(CalendarMode.SOLAR) }
    var selectedSolar by remember { mutableStateOf(todaySolar) }
    var displaySolarMonth by remember { mutableStateOf(YearMonth.from(todaySolar)) }
    var displayHijriYear by remember(hijriOffsetDays) { mutableStateOf(todayHijri.get(ChronoField.YEAR)) }
    var displayHijriMonth by remember(hijriOffsetDays) { mutableStateOf(todayHijri.get(ChronoField.MONTH_OF_YEAR)) }
    var showConverter by remember { mutableStateOf(false) }

    val selectedHijri = remember(selectedSolar, hijriOffsetDays) {
        hijriFromSolar(selectedSolar, hijriOffsetDays)
    }

    val cells = remember(mode, displaySolarMonth, displayHijriYear, displayHijriMonth, hijriOffsetDays) {
        if (mode == CalendarMode.SOLAR) {
            buildSolarMonthGrid(displaySolarMonth, hijriOffsetDays)
        } else {
            buildHijriMonthGrid(displayHijriYear, displayHijriMonth, hijriOffsetDays)
        }
    }

    val headerTitle = remember(mode, displaySolarMonth, displayHijriYear, displayHijriMonth) {
        if (mode == CalendarMode.SOLAR) {
            displaySolarMonth.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault()))
        } else {
            "${hijriMonthName(displayHijriMonth)} $displayHijriYear AH"
        }
    }

    fun stepMonth(delta: Int) {
        if (mode == CalendarMode.SOLAR) {
            displaySolarMonth = displaySolarMonth.plusMonths(delta.toLong())
        } else {
            var m = displayHijriMonth + delta
            var y = displayHijriYear
            while (m > 12) {
                m -= 12
                y++
            }
            while (m < 1) {
                m += 12
                y--
            }
            displayHijriYear = y
            displayHijriMonth = m
        }
    }

    fun jumpToToday() {
        selectedSolar = todaySolar
        displaySolarMonth = YearMonth.from(todaySolar)
        displayHijriYear = todayHijri.get(ChronoField.YEAR)
        displayHijriMonth = todayHijri.get(ChronoField.MONTH_OF_YEAR)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Top Mode Switch & Converter Button
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Row(modifier = Modifier.padding(3.dp)) {
                    CalendarModeChip("Solar", mode == CalendarMode.SOLAR) {
                        mode = CalendarMode.SOLAR
                        displaySolarMonth = YearMonth.from(selectedSolar)
                    }
                    CalendarModeChip("Islamic", mode == CalendarMode.ISLAMIC) {
                        mode = CalendarMode.ISLAMIC
                        val h = hijriFromSolar(selectedSolar, hijriOffsetDays)
                        displayHijriYear = h.get(ChronoField.YEAR)
                        displayHijriMonth = h.get(ChronoField.MONTH_OF_YEAR)
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilledTonalButton(
                    onClick = { jumpToToday() },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Text("Today", fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = { showConverter = true },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Text("Convert", fontSize = 12.sp)
                }
            }
        }

        // Region & Moon-Sighting Offset Bar
        val regionName = HIJRI_REGIONS.firstOrNull { it.id == selectedRegionId }?.label ?: "Custom"
        val offsetBadge = if (hijriOffsetDays > 0) "+${hijriOffsetDays}d" else "${hijriOffsetDays}d"
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable { showRegionDialog = true }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Region: $regionName ($offsetBadge)",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "Change",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        // Month Header Navigation
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { stepMonth(-1) }) {
                    Text("◀", fontSize = 16.sp, color = MaterialTheme.colorScheme.primary)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = headerTitle,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    val subRange = if (cells.isNotEmpty()) {
                        val first = cells.first { it.isCurrentMonth }
                        val last = cells.last { it.isCurrentMonth }
                        if (mode == CalendarMode.SOLAR) {
                            val fm = hijriMonthName(first.hijri.get(ChronoField.MONTH_OF_YEAR))
                            val lm = hijriMonthName(last.hijri.get(ChronoField.MONTH_OF_YEAR))
                            val fy = first.hijri.get(ChronoField.YEAR)
                            if (fm == lm) "$fm $fy AH" else "$fm – $lm $fy AH"
                        } else {
                            val fmt = DateTimeFormatter.ofPattern("MMM yyyy", Locale.getDefault())
                            val fs = first.solar.format(fmt)
                            val ls = last.solar.format(fmt)
                            if (fs == ls) fs else "$fs – $ls"
                        }
                    } else ""
                    if (subRange.isNotEmpty()) {
                        Text(
                            text = subRange,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = { stepMonth(1) }) {
                    Text("▶", fontSize = 16.sp, color = MaterialTheme.colorScheme.primary)
                }
            }
        }

        // Calendar Grid
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp
        ) {
            Column(modifier = Modifier.padding(8.dp)) {
                // Weekday labels (Sun .. Sat)
                val weekDays = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
                Row(modifier = Modifier.fillMaxWidth()) {
                    weekDays.forEachIndexed { idx, label ->
                        Text(
                            text = label,
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Center,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (idx == 5) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))

                // 6 rows x 7 cols
                val rows = cells.chunked(7)
                rows.forEach { week ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        week.forEach { cell ->
                            val isToday = cell.solar == todaySolar
                            val isSelected = cell.solar == selectedSolar
                            val primaryNum = if (mode == CalendarMode.SOLAR) {
                                cell.solar.dayOfMonth.toString()
                            } else {
                                cell.hijri.get(ChronoField.DAY_OF_MONTH).toString()
                            }
                            val secondaryNum = if (mode == CalendarMode.SOLAR) {
                                cell.hijri.get(ChronoField.DAY_OF_MONTH).toString()
                            } else {
                                cell.solar.dayOfMonth.toString()
                            }

                            val bgColor = when {
                                isSelected -> MaterialTheme.colorScheme.primary
                                isToday -> MaterialTheme.colorScheme.primaryContainer
                                else -> Color.Transparent
                            }
                            val primaryColor = when {
                                isSelected -> MaterialTheme.colorScheme.onPrimary
                                !cell.isCurrentMonth -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                isToday -> MaterialTheme.colorScheme.onPrimaryContainer
                                else -> MaterialTheme.colorScheme.onSurface
                            }
                            val secondaryColor = when {
                                isSelected -> MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                                !cell.isCurrentMonth -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                                else -> MaterialTheme.colorScheme.secondary
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(0.95f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(bgColor)
                                    .then(
                                        if (isToday && !isSelected) {
                                            Modifier.border(1.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(10.dp))
                                        } else Modifier
                                    )
                                    .clickable { selectedSolar = cell.solar },
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = primaryNum,
                                        fontSize = 14.sp,
                                        fontWeight = if (isToday || isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = primaryColor
                                    )
                                    Text(
                                        text = secondaryNum,
                                        fontSize = 10.sp,
                                        color = secondaryColor
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(3.dp))
                }
            }
        }

        // Selected Date Details Card
        val hYear = selectedHijri.get(ChronoField.YEAR)
        val hMonth = selectedHijri.get(ChronoField.MONTH_OF_YEAR)
        val hDay = selectedHijri.get(ChronoField.DAY_OF_MONTH)
        val solarFormatted = selectedSolar.format(
            DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.getDefault())
        )
        val hijriFormatted = "$hDay ${hijriMonthName(hMonth)} $hYear AH"
        val phase = lunarPhaseLabel(hDay)
        val event = notableIslamicEvent(hMonth, hDay)

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (selectedSolar == todaySolar) "Today" else "Selected Date",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = "Lunar: $phase",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                Text(
                    text = "Solar: $solarFormatted",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Islamic: $hijriFormatted",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.secondary
                )
                if (event != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Event: $event",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
    }

    if (showConverter) {
        DateConverterDialog(
            initialSolar = selectedSolar,
            hijriOffsetDays = hijriOffsetDays,
            onJumpToDate = { targetSolar ->
                selectedSolar = targetSolar
                displaySolarMonth = YearMonth.from(targetSolar)
                val h = hijriFromSolar(targetSolar, hijriOffsetDays)
                displayHijriYear = h.get(ChronoField.YEAR)
                displayHijriMonth = h.get(ChronoField.MONTH_OF_YEAR)
                showConverter = false
            },
            onDismiss = { showConverter = false }
        )
    }

    if (showRegionDialog) {
        RegionPickerDialog(
            selectedRegionId = selectedRegionId,
            currentOffsetDays = hijriOffsetDays,
            onApply = { regionId, offsetDays ->
                selectedRegionId = regionId
                hijriOffsetDays = offsetDays
                prefs.edit()
                    .putString(KEY_REGION_ID, regionId)
                    .putInt(KEY_OFFSET_DAYS, offsetDays)
                    .apply()
                showRegionDialog = false
            },
            onDismiss = { showRegionDialog = false }
        )
    }
}

@Composable
private fun RegionPickerDialog(
    selectedRegionId: String,
    currentOffsetDays: Int,
    onApply: (String, Int) -> Unit,
    onDismiss: () -> Unit
) {
    var tempRegionId by remember { mutableStateOf(selectedRegionId) }
    var tempOffset by remember { mutableStateOf(currentOffsetDays) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Location & Moon Sighting", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Select your region so the Islamic date matches local moon sighting:",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                HIJRI_REGIONS.forEach { region ->
                    val isSelected = tempRegionId == region.id
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                tempRegionId = region.id
                                tempOffset = region.defaultOffsetDays
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = region.label,
                                fontSize = 13.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (region.defaultOffsetDays > 0) "+${region.defaultOffsetDays}d" else "${region.defaultOffsetDays}d",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                Divider()

                Text("Fine-tune Hijri Day Offset", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(-2, -1, 0, 1, 2).forEach { off ->
                        val active = tempOffset == off
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    tempOffset = off
                                    if (HIJRI_REGIONS.none { it.id == tempRegionId && it.defaultOffsetDays == off }) {
                                        tempRegionId = "custom"
                                    }
                                }
                        ) {
                            Text(
                                text = if (off > 0) "+$off" else "$off",
                                textAlign = TextAlign.Center,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onApply(tempRegionId, tempOffset) }) {
                Text("Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun CalendarModeChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = text,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateConverterDialog(
    initialSolar: LocalDate,
    hijriOffsetDays: Int,
    onJumpToDate: (LocalDate) -> Unit,
    onDismiss: () -> Unit
) {
    var solarInput by remember { mutableStateOf(initialSolar.toString()) }
    val initHijri = remember(initialSolar, hijriOffsetDays) { hijriFromSolar(initialSolar, hijriOffsetDays) }
    var hYearInput by remember { mutableStateOf(initHijri.get(ChronoField.YEAR).toString()) }
    var hMonthInput by remember { mutableStateOf(initHijri.get(ChronoField.MONTH_OF_YEAR).toString()) }
    var hDayInput by remember { mutableStateOf(initHijri.get(ChronoField.DAY_OF_MONTH).toString()) }
    var resultText by remember { mutableStateOf("") }
    var convertedSolar by remember { mutableStateOf<LocalDate?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Solar ↔ Islamic Converter", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Solar (YYYY-MM-DD) → Islamic", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = solarInput,
                        onValueChange = { solarInput = it },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        placeholder = { Text("2026-12-06") }
                    )
                    Button(onClick = {
                        try {
                            val d = LocalDate.parse(solarInput.trim())
                            val h = hijriFromSolar(d, hijriOffsetDays)
                            val hy = h.get(ChronoField.YEAR)
                            val hm = h.get(ChronoField.MONTH_OF_YEAR)
                            val hd = h.get(ChronoField.DAY_OF_MONTH)
                            resultText = "Islamic: $hd ${hijriMonthName(hm)} $hy AH"
                            convertedSolar = d
                        } catch (_: Exception) {
                            resultText = "Invalid Solar date (use YYYY-MM-DD)"
                            convertedSolar = null
                        }
                    }) {
                        Text("To Hijri")
                    }
                }

                Divider()

                Text("Islamic (Year / Month / Day) → Solar", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = hYearInput,
                        onValueChange = { hYearInput = it },
                        label = { Text("Year") },
                        singleLine = true,
                        modifier = Modifier.weight(1.2f)
                    )
                    OutlinedTextField(
                        value = hMonthInput,
                        onValueChange = { hMonthInput = it },
                        label = { Text("Mo") },
                        singleLine = true,
                        modifier = Modifier.weight(0.9f)
                    )
                    OutlinedTextField(
                        value = hDayInput,
                        onValueChange = { hDayInput = it },
                        label = { Text("Day") },
                        singleLine = true,
                        modifier = Modifier.weight(0.9f)
                    )
                }
                Button(
                    onClick = {
                        try {
                            val y = hYearInput.trim().toInt()
                            val m = hMonthInput.trim().toInt()
                            val d = hDayInput.trim().toInt()
                            val h = HijrahChronology.INSTANCE.date(y, m, d)
                            val s = solarFromHijri(h, hijriOffsetDays)
                            resultText = "Solar: ${s.format(DateTimeFormatter.ofPattern("EEE, d MMM yyyy"))}"
                            convertedSolar = s
                        } catch (_: Exception) {
                            resultText = "Invalid Islamic date"
                            convertedSolar = null
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("To Solar")
                }

                if (resultText.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = resultText,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (convertedSolar != null) {
                TextButton(onClick = { onJumpToDate(convertedSolar!!) }) {
                    Text("Open on Calendar")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

private fun buildSolarMonthGrid(month: YearMonth, hijriOffsetDays: Int): List<DayCell> {
    val firstOfMonth = month.atDay(1)
    // Sunday = 0 .. Saturday = 6
    val offset = firstOfMonth.dayOfWeek.value % 7
    val start = firstOfMonth.minusDays(offset.toLong())
    return (0 until 42).map { i ->
        val d = start.plusDays(i.toLong())
        DayCell(
            solar = d,
            hijri = hijriFromSolar(d, hijriOffsetDays),
            isCurrentMonth = d.year == month.year && d.monthValue == month.monthValue
        )
    }
}

private fun buildHijriMonthGrid(hijriYear: Int, hijriMonth: Int, hijriOffsetDays: Int): List<DayCell> {
    val firstHijri = HijrahChronology.INSTANCE.date(hijriYear, hijriMonth, 1)
    val firstSolar = solarFromHijri(firstHijri, hijriOffsetDays)
    val offset = firstSolar.dayOfWeek.value % 7
    val startSolar = firstSolar.minusDays(offset.toLong())
    return (0 until 42).map { i ->
        val s = startSolar.plusDays(i.toLong())
        val h = hijriFromSolar(s, hijriOffsetDays)
        DayCell(
            solar = s,
            hijri = h,
            isCurrentMonth = h.get(ChronoField.YEAR) == hijriYear &&
                h.get(ChronoField.MONTH_OF_YEAR) == hijriMonth
        )
    }
}
