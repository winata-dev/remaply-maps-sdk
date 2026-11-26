package com.remaply.maps

import com.remaply.maps.directions.DirectionsController
import com.remaply.maps.directions.RemaplyDirections
import com.remaply.maps.directions.TravelProfile
import com.remaply.maps.directions.Waypoint
import com.remaply.maps.geo.LatLon
import com.remaply.maps.api.RemaplyClient
import com.remaply.maps.search.SearchController
import com.remaply.maps.search.RemaplySearch
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val PLACES = """{"results":[{"id":"1","name":"Colonial War Memorial Hospital","location":{"lat":-18.13,"lon":178.43}}]}"""

/** Controllers run on Dispatchers.Main; the mock API answers on the same test dispatcher. */
@OptIn(ExperimentalCoroutinesApi::class)
private fun withApi(answer: (String) -> Pair<HttpStatusCode, String>, test: suspend TestScope.(RemaplyClient, MutableList<String>) -> Unit) = runTest {
    val main = StandardTestDispatcher(testScheduler)
    Dispatchers.setMain(main)
    val requests = mutableListOf<String>()
    // Requests to the API need a key; the mock API does not check it.
    RemaplyConfig.explicitApiKey = "rmp_pk_test"
    try {
        val client = HttpClient(MockEngine) {
            engine {
                dispatcher = main
                addHandler { request ->
                    requests += request.url.encodedPath
                    val (status, body) = answer(request.url.encodedPath)
                    respond(body, status, headersOf("Content-Type", "application/json"))
                }
            }
        }
        test(RemaplyClient(client), requests)
    } finally {
        Dispatchers.resetMain()
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class SearchControllerTest {
    @Test
    fun typingSearchesOnceAfterTheDebounceAndShowsTheResults() = withApi({ HttpStatusCode.OK to PLACES }) { client, requests ->
        val controller = SearchController(RemaplySearch(client))
        controller.setText("hosp")
        controller.setText("hospital")
        // Fetching from the first key press: no "no results" during the debounce.
        assertTrue(controller.state.value.isFetching)
        advanceUntilIdle()
        val state = controller.state.value
        assertEquals(listOf("Colonial War Memorial Hospital"), state.results.map { it.name })
        assertFalse(state.isFetching)
        assertEquals(listOf("/v1/search"), requests)
        controller.close()
    }

    @Test
    fun apiErrorsBecomeCopy() = withApi({ HttpStatusCode.Forbidden to """{"error":{"code":"scope_not_allowed","message":"x"}}""" }) { client, _ ->
        val controller = SearchController(RemaplySearch(client))
        controller.setText("suva")
        advanceUntilIdle()
        assertEquals("The API key has no search scope. Add it in Remaply Console.", controller.state.value.errorMessage)
        controller.close()
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class DirectionsControllerTest {
    private val route = Fixtures.SUVA_ROUTE_JSON

    @Test
    fun routesAreFetchedOnceTheTripIsComplete() = withApi({ HttpStatusCode.OK to route }) { client, requests ->
        val controller = DirectionsController(RemaplyDirections(client))
        controller.reset(Waypoint("Hospital", LatLon(-18.12, 178.45)))
        advanceUntilIdle()
        assertTrue(requests.isEmpty())
        assertEquals(0, controller.state.value.pickTarget)
        controller.pickOnMap(LatLon(-18.14, 178.44))
        advanceUntilIdle()
        val state = controller.state.value
        assertEquals(1, state.routes.size)
        assertEquals("-18.14000, 178.44000", state.waypoints[0]?.label)
        assertNull(state.pickTarget)
        // Back to a profile already asked for: from the cache, no request.
        controller.setProfile(TravelProfile.FOOT)
        advanceUntilIdle()
        controller.setProfile(TravelProfile.CAR)
        advanceUntilIdle()
        assertEquals(2, requests.size)
        controller.close()
    }

    @Test
    fun aRouteErrorIsShownAndTheRoutesCleared() = withApi({ HttpStatusCode.NotFound to """{"error":{"code":"route_not_found","message":"x"}}""" }) { client, _ ->
        val controller = DirectionsController(RemaplyDirections(client))
        controller.setWaypoint(0, Waypoint("A", LatLon(-18.1, 178.4)))
        controller.setWaypoint(1, Waypoint("B", LatLon(-17.8, 177.4)))
        advanceUntilIdle()
        assertEquals("No route connects these places for this way of travelling.", controller.state.value.errorMessage)
        assertTrue(controller.state.value.routes.isEmpty())
        controller.close()
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class NavigationControllerTest {
    private val route = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
        .decodeFromString(com.remaply.maps.directions.RouteResponse.serializer(), Fixtures.SUVA_ROUTE_JSON).routes.single()

    // One station ~40 m off the road two thirds along the route, one 2 km away from it.
    private val onRoute = route.points[route.points.size * 2 / 3].let { LatLon(it.lat + 0.0003, it.lon) }
    private val offRoute = LatLon(route.points.first().lat + 0.02, route.points.first().lon)
    private val stations = """{"results":[
        {"id":"far","name":"Far Fuel","location":{"lat":${offRoute.lat},"lon":${offRoute.lon}}},
        {"id":"near","name":"Total Flagstaff","location":{"lat":${onRoute.lat},"lon":${onRoute.lon}}}]}"""

    private fun answer(path: String) = when (path) {
        "/v1/reverse" -> HttpStatusCode.OK to stations
        else -> HttpStatusCode.OK to Fixtures.SUVA_ROUTE_JSON
    }

    @Test
    fun fuelOnRouteKeepsStationsNearTheRoadAheadAndAddStopRoutesThroughIt() = withApi(::answer) { client, requests ->
        val controller = com.remaply.maps.navigation.RemaplyNavigator(RemaplyDirections(client), RemaplySearch(client))
        val start = route.points.first()
        controller.start(
            route,
            listOf(Waypoint("Start", start), Waypoint("Hospital", route.points.last())),
            TravelProfile.CAR,
            simulate = false,
        )
        controller.onLocation(com.remaply.maps.navigation.LocationFix(start.lat, start.lon, 5.0, -1.0, 0.0, 0))
        controller.showAlongRoute(com.remaply.maps.navigation.AlongRouteKind.FUEL)
        assertTrue(controller.state.value.alongRoute.isLoading)
        advanceUntilIdle()
        val along = controller.state.value.alongRoute
        assertEquals(listOf("Total Flagstaff"), along.places.map { it.place.name })
        assertTrue(along.places.single().distanceM in 1500.0..2600.0, "ahead ${along.places.single().distanceM}")
        // Every search is around a point of the road ahead: a 3.3 km route needs a few.
        assertTrue(requests.count { it == "/v1/reverse" } in 2..10)

        controller.addStop(along.places.single().place)
        advanceUntilIdle()
        val state = controller.state.value
        assertEquals(listOf("Total Flagstaff", "Hospital"), state.destinations.map { it.label })
        assertEquals(com.remaply.maps.navigation.NavigationStatus.NAVIGATING, state.status)
        assertFalse(state.alongRoute.isShown)
        assertEquals("/v1/route", requests.last())
        controller.close()
    }

    @Test
    fun theBannerShowsTheNextRoadAndTheTurnAfterIt() = withApi(::answer) { client, _ ->
        val controller = com.remaply.maps.navigation.RemaplyNavigator(RemaplyDirections(client), RemaplySearch(client))
        val start = route.points.first()
        controller.start(route, listOf(Waypoint("Start", start), Waypoint("Hospital", route.points.last())), TravelProfile.CAR, simulate = false)
        controller.onLocation(com.remaply.maps.navigation.LocationFix(start.lat, start.lon, 5.0, 270.0, 8.0, 0))
        val state = controller.state.value
        assertEquals("Rewa Street", state.bannerTitle)
        assertEquals("Turn right onto Milverton Road.", state.thenStep?.instruction)
        assertEquals("turn right", state.thenStep?.maneuver?.shortLabel)
        assertTrue(state.thenDistanceM in 550.0..650.0, "then ${state.thenDistanceM}")
        assertTrue(state.speedKmh in 28.7..28.9)
        assertEquals(7, state.upcomingSteps.size)
        controller.close()
    }
}
