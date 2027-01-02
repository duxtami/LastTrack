// SPDX-License-Identifier: GPL-3.0-or-later
package LasTrack.duxtami.app.ui.maps

import java.io.InputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.zip.ZipInputStream

/** Small, bounded round-based search for the bundled GTFS snapshot. No coordinate inference. */
internal class LocalTimetable(input: InputStream) {
    private val stops = mutableMapOf<String, StopPin>()
    private val lines = mutableMapOf<String, String>()
    private val calendar = mutableMapOf<String, List<String>>()
    private val runs = mutableMapOf<String, List<String>>()
    private data class Call(val id: String, val arrival: Int, val departure: Int)
    private val calls = mutableMapOf<String, MutableList<Call>>()
    private val periods = mutableMapOf<String, MutableList<IntArray>>()
    private val links = mutableMapOf<String, MutableMap<String, Int>>()
    private val fares = mutableMapOf<String,String>()
    private val prices = mutableMapOf<String,String>()

    private fun seconds(hms: String) = hms.split(':').fold(0) { s, n -> s * 60 + n.toInt() }
    init {
        ZipInputStream(input).use { zip ->
            while (true) {
                val name = zip.nextEntry?.name ?: break
                if (name !in setOf("stops.txt","stop_times.txt","trips.txt","calendar.txt","routes.txt",
                        "frequencies.txt","fare_attributes.txt","fare_rules.txt","transfers.txt")) continue
                zip.bufferedReader().lineSequence().drop(1).filter(String::isNotBlank).forEach { row ->
                    val c = if ('"' in row) row.split(Regex(",(?=(?:[^\"]*\"[^\"]*\")*[^\"]*$)")).map { it.trim('"') }
                        else row.split(',')
                    when (name) {
                        "stops.txt" -> stops[c[0]] = StopPin(c[1],c[2].toDouble(),c[3].toDouble())
                        "stop_times.txt" -> calls.getOrPut(c[0]) { mutableListOf() }.add(Call(c[3],seconds(c[1]),seconds(c[2])))
                        "calendar.txt" -> calendar[c[0]] = c
                        "trips.txt" -> runs[c[2]] = c
                        "routes.txt" -> if (!c[0].startsWith("auto_")) {
                            val type = when (c[4]) { "0" -> "Tram"; "1" -> "Metro"; "2" -> "Rail"; "4" -> "Ferry"; else -> "Bus" }
                            lines[c[0]] = type + " " + c[2].ifBlank { c[3] }
                        }
                        "frequencies.txt" -> periods.getOrPut(c[0]) { mutableListOf() }
                            .add(intArrayOf(seconds(c[1]),seconds(c[2]),c[3].toInt()))
                        "fare_attributes.txt" -> prices[c[0]] = c[2] + " " + c[1]
                        "fare_rules.txt" -> fares[c[1]] = c[0]
                        "transfers.txt" -> if (c[2] == "2") links.getOrPut(c[0]) { mutableMapOf() }[c[1]] = c[3].toInt()
                    }
                }
            }
        }
    }

    private val interchanges = stops.entries.groupBy { it.value.name }

    fun search(text: String): List<StopPin> {
        fun key(s: String) = s.lowercase().filter(Char::isLetterOrDigit)
        val q = key(text)
        return stops.values.filter { q.length >= 2 && q in key(it.name) }
            .distinctBy { key(it.name) }.sortedBy { it.name.length }.take(10)
    }

    fun plan(origin: StopPin, destination: StopPin, now: Instant): List<Trip> {
        val date = now.atZone(ZoneId.of("Asia/Kolkata"))
        val day = date.toLocalDate().format(DateTimeFormatter.BASIC_ISO_DATE)
        val midnight = date.toLocalDate().atStartOfDay(date.zone).toEpochSecond()
        val allowed = calendar.filterValues { it[date.dayOfWeek.value] == "1" && day >= it[8] && day <= it[9] }
        require(allowed.isNotEmpty()) { "Timetable outside its validity dates" }
        fun approach(a: StopPin, b: StopPin, start: Long, min: Int = 0): Ride {
            val m = a.distance(b)
            return Ride(a,b,"Walk","",start,start + maxOf(min,m + 30),"Approx. straight-line gap",m)
        }
        var reachable = stops.mapNotNull { (id, stop) ->
            if (origin.distance(stop) <= 700) id to listOf(approach(origin,stop,now.epochSecond)) else null
        }.toMap()
        val results = mutableListOf<Trip>()
        repeat(3) {
            if (reachable.isEmpty()) return@repeat
            val next = mutableMapOf<String,List<Ride>>()
            for ((id, run) in runs) {
                val line = lines[run[0]] ?: continue
                if (run[1] !in allowed) continue
                val path = calls[id] ?: continue
                var prefix: List<Ride>? = null
                var board: Call? = null
                var shift = Int.MAX_VALUE
                for (call in path) {
                    val stop = stops[call.id] ?: continue
                    if (prefix != null && board != null) {
                        val finish = midnight + call.arrival + shift
                        val start = midnight + board.departure + shift
                        if (finish >= start && finish - now.epochSecond < 21600 &&
                            finish < (next[call.id]?.last()?.end ?: Long.MAX_VALUE)) {
                            val ride = Ride(stops.getValue(board.id),stop,line,run[3],start,finish,
                                if (id in periods) "Frequency estimate" else "Scheduled",
                                fare = fares[run[0]]?.let { prices[it] }.orEmpty())
                            next[call.id] = prefix + ride
                        }
                    }
                    val before = reachable[call.id] ?: continue
                    val ready = (before.last().end - midnight).toInt()
                    val start = path.first().departure
                    val needed = ready - call.departure + start
                    val departure = if (id !in periods) start.takeIf { it >= needed } else {
                        periods[id]?.mapNotNull { (a,b,h) ->
                            // Non-exact frequencies: typical half-headway wait within the operating window.
                            maxOf(a,needed + h / 2).takeIf { it < b }
                        }?.minOrNull()
                    } ?: continue
                    if (departure - start < shift) {
                        shift = departure - start
                        board = call
                        prefix = before
                    }
                }
            }
            val transfers = mutableMapOf<String,List<Ride>>()
            for ((id, legs) in next) {
                val last = legs.last()
                val walk = approach(last.to,destination,last.end)
                if (walk.walk <= 700) results.add(Trip(legs + walk))
                fun link(target: String, time: Int) {
                    val stop = stops[target] ?: return
                    val change = approach(last.to,stop,last.end,time)
                    if (change.end < (transfers[target]?.last()?.end ?: Long.MAX_VALUE)) transfers[target] = legs + change
                }
                link(id,180)
                links[id]?.forEach { (target, min) -> link(target,min) }
                // Only link duplicate stop IDs at the same named interchange.
                for ((other,pin) in interchanges[last.to.name].orEmpty()) if (id != other && last.to.distance(pin) < 100 &&
                    links[id]?.containsKey(other) != true) link(other,240)
            }
            reachable = transfers
        }
        return results.sortedBy { it.finish }.distinctBy { trip -> trip.legs.map { it.line } }
    }
}
