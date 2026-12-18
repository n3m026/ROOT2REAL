package io.github.luffy016.rtr

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.todayIn
import kotlin.time.Clock
import kotlin.time.Instant

// Small date helpers named after the java.time calls they replace, so the engine and app read the same on every platform.

fun LocalDate.plusDays(n: Long): LocalDate = plus(n, DateTimeUnit.DAY)
fun LocalDate.plusDays(n: Int): LocalDate = plus(n, DateTimeUnit.DAY)
fun LocalDate.minusDays(n: Long): LocalDate = minus(n, DateTimeUnit.DAY)
fun LocalDate.minusDays(n: Int): LocalDate = minus(n, DateTimeUnit.DAY)

/** Whole days from [from] to [to] (negative if [to] is earlier). */
fun daysBetween(from: LocalDate, to: LocalDate): Long = from.daysUntil(to).toLong()

fun systemZone(): TimeZone = TimeZone.currentSystemDefault()
fun today(zone: TimeZone = systemZone()): LocalDate = Clock.System.todayIn(zone)
fun now(): Instant = Clock.System.now()
