package dev.fit3companion

import org.junit.Test

/** live check against the real services; run by hand with LIVE=1: ./gradlew testDebugUnitTest --tests '*ShareLiveTest*' -i */
class ShareLiveTest {
    private fun live() = System.getenv("LIVE") != null

    @Test fun share() {
        if (!live()) return
        Str.id = true
        val shared = listOf(
            "https://maps.app.goo.gl/fnUuPCiV7pzrP5Lf6",                    // Teknologi Informasi UMY: coordinates in the link
            "https://maps.app.goo.gl/dNUUkvubzoXAyDiU9",                    // Sagan Heritage Hotel: no coordinates
            "Buzzstop Coffee\nhttps://maps.app.goo.gl/1pAnjVKMDZRyNQNR8",   // coordinates; its place id points 7 km away
        )
        for (t in shared) {
            val p = try { Places.fromShared(t, null) } catch (e: Throwable) { "ERROR $e" }
            println("LIVE  ${t.replace("\n", " | ")}\n   -> $p")
        }
    }
}
