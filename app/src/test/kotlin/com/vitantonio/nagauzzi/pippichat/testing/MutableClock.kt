package com.vitantonio.nagauzzi.pippichat.testing

import java.time.Clock
import java.time.Instant
import java.time.ZoneId

class MutableClock(
    var now: Instant,
    private val zoneId: ZoneId = ZoneId.of("Asia/Tokyo"),
) : Clock() {
    override fun getZone(): ZoneId = zoneId

    override fun withZone(zone: ZoneId): Clock = MutableClock(now, zone)

    override fun instant(): Instant = now
}
