package dev.fit3companion

import org.junit.Assert.assertEquals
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
}
