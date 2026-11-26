package com.remaply.maps

import com.remaply.maps.RemaplyConfig
import com.remaply.maps.directions.Maneuver
import com.remaply.maps.geo.Geo
import com.remaply.maps.geo.LatLon
import com.remaply.maps.map.MapBounds
import com.remaply.maps.map.MapGeometry
import com.remaply.maps.map.MapSettings
import com.remaply.maps.map.MapStyleException
import com.remaply.maps.map.MapStyleLoader
import com.remaply.maps.map.TileJson
import com.remaply.maps.api.RemaplyClient
import com.remaply.maps.search.Address
import com.remaply.maps.search.Place
import com.remaply.maps.util.Format
import io.ktor.client.HttpClient
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FormatTest {
    @Test
    fun durationRoundsToMinutesAndAddsHours() {
        assertEquals("1 min", Format.duration(20.0))
        assertEquals("2 min", Format.duration(90.0))
        assertEquals("1 h", Format.duration(3600.0))
        assertEquals("1 h 2 min", Format.duration(3720.0))
    }

    @Test
    fun distanceAsTheWebApp() {
        assertEquals("850 m", Format.distance(850.0))
        assertEquals("1.2 km", Format.distance(1234.0))
        assertEquals("2 km", Format.distance(2000.0))
    }

    @Test
    fun maneuverDistanceRoundsForDrivers() {
        assertEquals("80 m", Format.maneuverDistance(83.0))
        assertEquals("450 m", Format.maneuverDistance(437.0))
        assertEquals("1 km", Format.maneuverDistance(990.0))
        assertEquals("1.2 km", Format.maneuverDistance(1234.0))
        assertEquals("12 km", Format.maneuverDistance(12_345.0))
    }

    @Test
    fun spokenDistance() {
        assertEquals("400 meters", Format.spokenDistance(398.0))
        assertEquals("10 meters", Format.spokenDistance(2.0))
        assertEquals("1.5 kilometers", Format.spokenDistance(1500.0))
        assertEquals("1 kilometer", Format.spokenDistance(990.0))
    }

    @Test
    fun coordinatesWithFixedDecimals() {
        assertEquals("-18.14160, 178.44190", Format.coordinates(-18.1416, 178.4419))
        assertEquals("0.00000, -0.50000", Format.coordinates(0.0, -0.5))
    }

    @Test
    fun placeAddressAndCategory() {
        val place = Place(
            id = "1", name = "x", category = "fast_food", location = LatLon(0.0, 0.0),
            address = Address(roadName = "Victoria Parade", buildingNumber = "12", province = "Central", country = "Fiji"),
        )
        assertEquals("12 Victoria Parade, Central, Fiji", place.formattedAddress)
        assertEquals("Fast food", place.formattedCategory)
    }

    @Test
    fun maneuverFromStepType() {
        assertEquals(Maneuver.RIGHT, Maneuver.of("turn_right"))
        assertEquals(Maneuver.ROUNDABOUT, Maneuver.of("roundabout_exit"))
        assertEquals(Maneuver.OTHER, Maneuver.of("something_new"))
    }
}

class GeoTest {
    @Test
    fun distanceAndBearing() {
        val a = LatLon(-18.0, 178.0)
        val b = LatLon(-18.0, 178.01)
        assertTrue(Geo.distanceM(a, b) in 1050.0..1060.0)
        assertTrue(Geo.bearingDeg(a, b) in 89.0..91.0)
    }

    @Test
    fun projectionOnASegment() {
        val a = LatLon(-18.0, 178.0)
        val b = LatLon(-18.0, 178.01)
        val p = LatLon(-18.001, 178.005)
        val projection = Geo.projectOnSegment(p, a, b)
        assertTrue(projection.fraction in 0.49..0.51)
        assertTrue(projection.distanceM in 105.0..117.0)
    }

    @Test
    fun distanceAcrossTheAntimeridian() {
        assertTrue(Geo.distanceM(LatLon(-16.8, 179.999), LatLon(-16.8, -179.999)) < 300)
    }
}

class MapGeometryTest {
    @Test
    fun unwrapsAcrossTheAntimeridian() {
        val line = listOf(LatLon(-16.8, 179.9), LatLon(-16.8, -179.9), LatLon(-16.7, -179.8))
        assertEquals(listOf(179.9, 180.1, 180.2), MapGeometry.unwrapLongitudes(line).map { (it.lon * 10).toLong() / 10.0 })
    }

    @Test
    fun boundsStayNarrowAcrossTheAntimeridian() {
        val bounds = MapGeometry.boundsOf(listOf(listOf(LatLon(-16.8, 179.9), LatLon(-16.7, -179.9))))!!
        assertEquals(179.9, bounds.west)
        assertTrue(bounds.east in 180.09..180.11)
    }

    @Test
    fun boundsOfNothingIsNull() {
        assertNull(MapGeometry.boundsOf(emptyList()))
        assertEquals(MapBounds(1.0, 2.0, 1.0, 2.0), MapGeometry.boundsOf(listOf(listOf(LatLon(2.0, 1.0)))))
    }
}

class MapStyleTest {
    private val repository = MapStyleLoader(RemaplyClient(HttpClient()))
    private val tileJson = TileJson(
        tiles = listOf("https://other.host/v1/tiles/remaply/{z}/{x}/{y}.mvt?v=remaply_1"),
        minzoom = 0,
        maxzoom = 15,
        bounds = listOf(-180.0, -85.0, 180.0, 85.0),
        attribution = "© Remaply",
    )

    @Test
    fun pointsTheSourceAndSpriteAtTheApiAndFixesGlyphs() {
        RemaplyConfig.remaplyApiBaseUrl = "https://api.example.com"
        val style = """
            {"version":8,"glyphs":"mapbox://fonts/remaply/{fontstack}/{range}.pbf",
             "sprite":"https://elsewhere.test/v1/sprites/remaply",
             "sources":{"remaply":{"type":"vector","url":"https://api.remaply.com/v1/tiles/remaply.json"}},
             "layers":[]}
        """.trimIndent()
        val prepared = Json.parseToJsonElement(repository.prepareStyle(style, tileJson, "remaply")).jsonObject
        val source = prepared["sources"]!!.jsonObject[MapSettings.SOURCE]!!.jsonObject
        assertEquals(
            "https://api.example.com/v1/tiles/remaply/{z}/{x}/{y}.mvt?v=remaply_1",
            source["tiles"]!!.jsonArray.single().jsonPrimitive.content,
        )
        assertNull(source["url"])
        assertEquals("https://api.example.com/v1/sprites/remaply", prepared["sprite"]!!.jsonPrimitive.content)
        assertEquals(MapSettings.FALLBACK_GLYPHS, prepared["glyphs"]!!.jsonPrimitive.content)
    }

    @Test
    fun addsAHiddenNavigationCopyOfTheBuildingNumbersOneZoomEarlier() {
        // The address-numbers layer of Remaply's default style.
        val style = """
            {"version":8,"sources":{"remaply":{"type":"vector"}},"layers":[
             {"id":"roads","type":"line","source":"remaply","source-layer":"roads"},
             {"id":"address-numbers","type":"symbol","source":"remaply","source-layer":"addresses",
              "filter":["all",["has","number"],[">=",["zoom"],["coalesce",["get","min_zoom"],0]]],
              "layout":{"text-field":["get","number"]}},
             {"id":"pois","type":"symbol","source":"remaply","source-layer":"pois"}]}
        """.trimIndent()
        val layers = Json.parseToJsonElement(repository.prepareStyle(style, tileJson, "remaply")).jsonObject["layers"]!!.jsonArray
        assertEquals(
            listOf("roads", "address-numbers", "address-numbers" + MapSettings.NAVIGATION_LAYER_SUFFIX, "pois"),
            layers.map { it.jsonObject["id"]!!.jsonPrimitive.content },
        )
        val copy = layers[2].jsonObject
        assertEquals("none", copy["layout"]!!.jsonObject["visibility"]!!.jsonPrimitive.content)
        assertEquals("[\"get\",\"number\"]", copy["layout"]!!.jsonObject["text-field"].toString())
        assertEquals(
            """["all",["has","number"],[">=",["zoom"],["coalesce",["-",["to-number",["get","min_zoom"],1],1],0]]]""",
            copy["filter"].toString(),
        )
        // The original is unchanged.
        assertNull(layers[1].jsonObject["layout"]!!.jsonObject["visibility"])
    }

    @Test
    fun rejectsAStyleWithoutTheSource() {
        assertFailsWith<MapStyleException> {
            repository.prepareStyle("""{"version":8,"sources":{},"layers":[]}""", tileJson, "remaply")
        }
    }
}
