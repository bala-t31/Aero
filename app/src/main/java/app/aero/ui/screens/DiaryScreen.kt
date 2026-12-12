package app.aero.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aero.AppContainer
import app.aero.R
import app.aero.data.AppSettings
import app.aero.data.Place
import app.aero.data.WeatherCode
import app.aero.data.db.DayRecord
import app.aero.ui.components.AeroCard
import app.aero.ui.components.CardTitle
import app.aero.ui.components.Dot
import app.aero.ui.components.GlassIconButton
import app.aero.ui.components.MiniBars
import app.aero.ui.components.RainBlue
import app.aero.ui.components.RowDivider
import app.aero.ui.components.TabPage
import app.aero.ui.components.WeatherIcon
import app.aero.ui.components.pressable
import app.aero.ui.components.tempColor
import app.aero.ui.theme.Aero
import app.aero.ui.theme.AeroType
import app.aero.util.Format
import app.aero.util.rememberHaptics
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

/** The weather diary: every day Aero has seen (plus a year of history fetched on first use). */
@Composable
fun DiaryScreen(
    container: AppContainer,
    settings: AppSettings,
    places: List<Place>,
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    val c = Aero.colors
    val place = places.getOrNull(selected) ?: return
    val dao = container.database.days()
    val key = place.diaryKey
    val today = LocalDate.now()

    LaunchedEffect(key) { runCatching { container.weather.backfill(place) } }

    var month by remember(key) { mutableStateOf(YearMonth.from(today)) }
    var picked by remember(key, month) { mutableStateOf<Long?>(null) }
    val monthDays by remember(key, month) {
        dao.range(key, month.atDay(1).toEpochDay(), month.atEndOfMonth().toEpochDay())
    }.collectAsState(initial = emptyList())
    val yearDays by remember(key, month.year) {
        dao.range(key, LocalDate.of(month.year, 1, 1).toEpochDay(), LocalDate.of(month.year, 12, 31).toEpochDay())
    }.collectAsState(initial = emptyList())
    val count by remember(key) { dao.count(key) }.collectAsState(initial = 0)
    val lastYear by produceState<DayRecord?>(null, key, count) { value = dao.get(key, today.minusYears(1).toEpochDay()) }
    val records by produceState<Triple<DayRecord?, DayRecord?, DayRecord?>>(Triple(null, null, null), key, count) {
        value = Triple(dao.hottest(key), dao.coldest(key), dao.wettest(key))
    }
    val first by produceState<Long?>(null, key, count) { value = dao.firstDay(key) }

    TabPage(title = "Diary", subtitle = place.name) {
        if (places.size > 1) item(key = "chips") { PlaceChips(places, selected, onSelect) }

        item(key = "calendar") {
            CalendarCard(month, monthDays, picked, today, settings,
                onPrev = { month = month.minusMonths(1) },
                onNext = { if (month < YearMonth.from(today)) month = month.plusMonths(1) },
                onPick = { picked = if (picked == it) null else it },
            )
        }

        val pickedRecord = picked?.let { p -> monthDays.firstOrNull { it.day == p } }
        if (pickedRecord != null) item(key = "picked") { DayDetail(pickedRecord, settings) }

        item(key = "stats") { MonthStats(month, monthDays, settings) }

        if (lastYear != null) item(key = "lastYear") {
            val ly = lastYear!!
            AeroCard(Modifier.fillMaxWidth()) {
                CardTitle("This day last year")
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    WeatherIcon(ly.code, true, 40.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(WeatherCode.label(ly.code), style = AeroType.bodyStrong, color = c.textPrimary)
                        Text(Format.shortDate(LocalDate.ofEpochDay(ly.day)), style = AeroType.caption, color = c.textSecondary)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("${Format.temp(ly.high, settings)} / ${Format.temp(ly.low, settings)}", style = AeroType.bodyStrong, color = c.textPrimary)
                        Text(if (ly.rain >= 0.2) Format.rain(ly.rain, settings) else "Dry", style = AeroType.caption, color = if (ly.rain >= 0.2) RainBlue else c.textSecondary)
                    }
                }
            }
        }

        item(key = "year") {
            val byMonth = (1..12).map { m -> yearDays.filter { LocalDate.ofEpochDay(it.day).monthValue == m } }
            AeroCard(Modifier.fillMaxWidth()) {
                CardTitle("Rain in ${month.year}", trailing = Format.rain(yearDays.sumOf { it.rain }, settings))
                Spacer(Modifier.height(14.dp))
                MiniBars(
                    values = byMonth.map { list -> list.sumOf { it.rain } },
                    labels = (1..12).map { m -> java.time.Month.of(m).getDisplayName(TextStyle.NARROW, Locale.US) },
                    color = RainBlue, height = 90.dp, highlight = month.monthValue - 1,
                )
                Spacer(Modifier.height(16.dp))
                CardTitle("Average high by month")
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth()) {
                    byMonth.forEach { list ->
                        val avg = if (list.isEmpty()) null else list.map { it.high }.average()
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                Modifier
                                    .size(14.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(if (avg == null) c.fillMuted else tempColor(avg)),
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(avg?.let { "${Format.tempValue(it, settings)}" } ?: "–", style = AeroType.caption.copy(fontSize = 10.sp), color = c.textSecondary)
                        }
                    }
                }
            }
        }

        item(key = "records") {
            val (hot, cold, wet) = records
            AeroCard(Modifier.fillMaxWidth(), padding = 0.dp) {
                Box(Modifier.padding(start = 18.dp, top = 16.dp, bottom = 4.dp)) { CardTitle("Records") }
                RecordRow("Hottest day", hot?.let { "${Format.temp(it.high, settings)} · ${Format.shortDate(LocalDate.ofEpochDay(it.day))}" })
                RowDivider()
                RecordRow("Coldest night", cold?.let { "${Format.temp(it.low, settings)} · ${Format.shortDate(LocalDate.ofEpochDay(it.day))}" })
                RowDivider()
                RecordRow("Wettest day", wet?.takeIf { it.rain > 0 }?.let { "${Format.rain(it.rain, settings)} · ${Format.shortDate(LocalDate.ofEpochDay(it.day))}" })
                Spacer(Modifier.height(4.dp))
            }
        }

        item(key = "footer") {
            Text(
                if (count == 0) "Building your diary…" else "$count days recorded${first?.let { " since ${Format.shortDate(LocalDate.ofEpochDay(it))}" } ?: ""}. History from the Open-Meteo archive; new days are written by Aero.",
                style = AeroType.caption, color = c.textTertiary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun CalendarCard(
    month: YearMonth,
    days: List<DayRecord>,
    picked: Long?,
    today: LocalDate,
    s: AppSettings,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onPick: (Long) -> Unit,
) {
    val c = Aero.colors
    val haptics = rememberHaptics()
    val byDay = days.associateBy { it.day }
    AeroCard(Modifier.fillMaxWidth(), padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlassIconButton(R.drawable.ic_chevron_left, "Previous month", onPrev, size = 36.dp)
            Text(Format.month(month.atDay(1)), style = AeroType.bodyStrong, color = c.textPrimary, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
            GlassIconButton(R.drawable.ic_chevron_right, "Next month", onNext, size = 36.dp)
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth()) {
            DayOfWeek.values().forEach { d ->
                Text(d.getDisplayName(TextStyle.NARROW, Locale.US), style = AeroType.caption, color = c.textTertiary, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
            }
        }
        Spacer(Modifier.height(6.dp))
        val lead = month.atDay(1).dayOfWeek.value - 1
        val cells = List(lead) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
        cells.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { date ->
                    Box(Modifier.weight(1f).aspectRatio(0.82f).padding(2.dp), contentAlignment = Alignment.Center) {
                        if (date != null) {
                            val r = byDay[date.toEpochDay()]
                            val isPicked = picked == date.toEpochDay()
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (r != null) tempColor(r.high).copy(alpha = if (c.isDark) 0.28f else 0.22f) else c.fillMuted.copy(alpha = 0.3f))
                                    .then(if (isPicked) Modifier.border(1.5.dp, c.accent, RoundedCornerShape(10.dp)) else if (date == today) Modifier.border(1.dp, c.textSecondary, RoundedCornerShape(10.dp)) else Modifier)
                                    .pressable(enabled = r != null, pressedScale = 0.92f, onPress = { haptics.tick() }) { onPick(date.toEpochDay()) }
                                    .padding(vertical = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text("${date.dayOfMonth}", style = AeroType.caption.copy(fontSize = 11.sp, lineHeight = 13.sp), color = c.textSecondary)
                                Text(r?.let { "${Format.tempValue(it.high, s)}°" } ?: " ", style = AeroType.caption.copy(fontSize = 12.sp, lineHeight = 14.sp), color = c.textPrimary)
                                if (r != null && r.rain >= 1.0) Dot(RainBlue, 5.dp) else Spacer(Modifier.height(5.dp))
                            }
                        }
                    }
                }
                repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun DayDetail(r: DayRecord, s: AppSettings) {
    val c = Aero.colors
    AeroCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            WeatherIcon(r.code, true, 40.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(Format.longDate(LocalDate.ofEpochDay(r.day)), style = AeroType.bodyStrong, color = c.textPrimary)
                Text(WeatherCode.label(r.code), style = AeroType.caption, color = c.textSecondary)
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MiniStat("High", Format.temp(r.high, s), Modifier.weight(1f))
            MiniStat("Low", Format.temp(r.low, s), Modifier.weight(1f))
            MiniStat("Rain", if (r.rain >= 0.1) Format.rain(r.rain, s) else "Dry", Modifier.weight(1f))
            MiniStat(if (r.aqi != null) "AQI" else "Wind", r.aqi?.toString() ?: "${Format.windValue(r.windMax, s)}", Modifier.weight(1f))
        }
    }
}

@Composable
private fun MiniStat(label: String, value: String, modifier: Modifier) {
    val c = Aero.colors
    Column(modifier) {
        Text(label, style = AeroType.caption, color = c.textSecondary)
        Text(value, style = AeroType.bodyStrong, color = c.textPrimary, maxLines = 1)
    }
}

@Composable
private fun MonthStats(month: YearMonth, days: List<DayRecord>, s: AppSettings) {
    val c = Aero.colors
    AeroCard(Modifier.fillMaxWidth()) {
        CardTitle(Format.month(month.atDay(1)).substringBefore(' ') + " at a glance")
        Spacer(Modifier.height(12.dp))
        if (days.isEmpty()) {
            Text("Nothing recorded for this month yet.", style = AeroType.caption, color = c.textSecondary)
            return@AeroCard
        }
        val hottest = days.maxBy { it.high }
        val coldest = days.minBy { it.low }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MiniStat("Avg high", Format.temp(days.map { it.high }.average(), s), Modifier.weight(1f))
            MiniStat("Avg low", Format.temp(days.map { it.low }.average(), s), Modifier.weight(1f))
            MiniStat("Rain", Format.rain(days.sumOf { it.rain }, s), Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MiniStat("Rainy days", "${days.count { it.rain >= 1.0 }}", Modifier.weight(1f))
            MiniStat("Hottest", "${Format.temp(hottest.high, s)} · ${LocalDate.ofEpochDay(hottest.day).dayOfMonth}", Modifier.weight(1f))
            MiniStat("Coldest", "${Format.temp(coldest.low, s)} · ${LocalDate.ofEpochDay(coldest.day).dayOfMonth}", Modifier.weight(1f))
        }
    }
}

@Composable
private fun RecordRow(label: String, value: String?) {
    val c = Aero.colors
    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = AeroType.body, color = c.textPrimary, modifier = Modifier.weight(1f))
        Text(value ?: "—", style = AeroType.subhead, color = c.textSecondary)
    }
}
