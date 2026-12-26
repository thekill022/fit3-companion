package dev.fit3companion

import org.junit.Test

/** live check against the real services; run by hand with LIVE=1: ./gradlew testDebugUnitTest --tests '*ShareLiveTest*' -i */
class ShareLiveTest {
    private fun live() = System.getenv("LIVE") != null

    @Test fun share() {
        if (!live()) return
        Str.id = true
        for (t in listOf("https://maps.app.goo.gl/fnUuPCiV7pzrP5Lf6", "https://maps.app.goo.gl/dNUUkvubzoXAyDiU9")) {
            val p = try { Places.fromShared(t, null) } catch (e: Throwable) { "ERROR $e" }
            println("LIVE  $t\n   -> $p")
        }
        for (q in listOf("Jl. Kartini, Terban", "Tamantirto, Kasihan")) {
            val p = try { Places.search(q, null).firstOrNull() } catch (e: Throwable) { "ERROR $e" }
            println("LIVE  search $q\n   -> $p")
        }
    }
}
