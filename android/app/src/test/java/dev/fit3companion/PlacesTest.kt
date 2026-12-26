package dev.fit3companion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlacesTest {
    private val jogja = LatLng(-7.80, 110.37)

    @Test fun placesWithEveryWordComeFirst() {
        // what Photon returned for "rektorat umy" (UMY's own rectorate has another name in OpenStreetMap)
        val got = listOf(
            Place("Gedung Rektorat UII", LatLng(-7.688, 110.414), "Sleman"),
            Place("Rektorat UMI", LatLng(-5.139, 119.446), "Makassar"),
            Place("Rektorat UMY", LatLng(-7.811, 110.321), "Kasihan, Bantul"),
        )
        assertEquals("Rektorat UMY", Places.rank(got, "rektorat umy", jogja).first().name)
    }

    @Test fun aliasesAndNearbyOrder() {
        val got = listOf(
            Place("Fakultas Teknik UMS", LatLng(-7.556, 110.771), "Pabelan"),
            Place("University Muhammadiyah Yogyakarta", LatLng(-7.811, 110.321), "Kasihan"),
        )
        assertEquals("University Muhammadiyah Yogyakarta", Places.rank(got, "universitas muhammadiyah", jogja).first().name)
    }

    @Test fun sharedLinkAddressAndJavaneseName() {
        // where maps.app.goo.gl/fnUuPCiV7pzrP5Lf6 leads (shortened)
        val url = Places.decode("https://www.google.com/maps/place/Teknologi+Informasi+UMY+%EA%A7%8B%EA%A6%A0%EA%A6%BC/@-7.8091897,110.319577,17z/data=!3m1!4b1!4m6!3m5!1s0x0:0x0!8m2!3d-7.8091897!4d110.3221519")
        assertEquals(LatLng(-7.8091897, 110.3221519), Places.coords(url))
        assertEquals("Teknologi Informasi UMY", Places.latinName("Teknologi Informasi UMY ꧋ꦠꦼꦏ꧀ꦤꦺꦴꦭꦺꦴꦒꦶ"))
        assertEquals("Café Ñ", Places.latinName("Café Ñ"))
    }

    @Test fun googlePlaceIdIsAPosition() {
        // links whose coordinates we know: the place id alone gives the same point (or within ~40 m)
        fun near(a: LatLng?, b: LatLng, m: Double) = a != null && Geo.distance(a, b) < m
        assertTrue(near(S2.fromGoogle("!1s0x2e7af80f77795adf:0x644f7c950b35b531"), LatLng(-7.8091897, 110.3221519), 1.0))
        assertTrue(near(S2.fromGoogle("!1s0x2e69f1125eb1d37f:0x71055a46f2aa1a5c"), LatLng(-6.2473807, 106.7912837), 50.0))
        // Sagan Heritage Hotel (its link has no coordinates): on Jl. Kartini, Terban
        assertTrue(near(S2.fromGoogle("data=!4m2!3m1!1s0x2e7a58349f9c6ce9:0x389570d853cce9aa"), LatLng(-7.7799, 110.3770), 30.0))
        // text without a place id
        assertEquals(null, S2.fromGoogle("no id here"))
    }

    @Test fun sharedRouteGivesTheDestination() {
        // a route shared from Google Maps: from you to a place, with the stops' coordinates in the data part
        val dir = "https://www.google.com/maps/dir/-7.78,110.36/Ayam+Pedas/@-7.79,110.35,15z/data=!3m1!4b1!4m9!4m8!1m1!4e1!1m5!1m1!1s0x2e7a:0x1!2m2!1d110.3456!2d-7.7712"
        assertEquals(LatLng(-7.7712, 110.3456), Places.coords(dir))
        assertEquals(LatLng(-7.80, 110.33), Places.coords("https://www.google.com/maps/dir/-7.78,110.36/-7.80,110.33/"))
    }
}
