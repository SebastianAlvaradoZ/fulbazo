package com.vapsa.fulbazo.data.remote

import com.vapsa.fulbazo.data.repository.toEntity
import com.vapsa.fulbazo.di.DataSourceModule
import com.vapsa.fulbazo.domain.model.ArequipaDistricts
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Revisa `datos/losas.json` (lo que se importa en Realtime Database) con el mismo
 * lector de la app: que cada losa se pueda mostrar en el mapa y esté en Arequipa.
 */
class LosasJsonTest {

    private val json: Json = DataSourceModule.provideJson()

    private val courts: Map<String, CourtDto> by lazy {
        val file = listOf(File("../datos/losas.json"), File("datos/losas.json")).first { it.exists() }
        val root = json.parseToJsonElement(file.readText()).jsonObject
        val losas = root.getValue("losas") as JsonObject
        losas.mapValues { (_, value) -> json.decodeFromJsonElement(CourtDto.serializer(), value) }
    }

    @Test
    fun everyCourtCanBeShownOnTheMap() {
        val invalid = courts.filter { (id, dto) -> dto.toEntity(id) == null }.keys

        assertTrue("Losas sin nombre o coordenadas: $invalid", invalid.isEmpty())
    }

    @Test
    fun everyCourtIsInArequipaWithAKnownDistrict() {
        courts.forEach { (id, dto) ->
            assertTrue("$id fuera de Arequipa", dto.latitude!! in -16.6..-16.2 && dto.longitude!! in -71.8..-71.3)
            assertTrue("$id con distrito desconocido: ${dto.district}", dto.district in ArequipaDistricts.all)
        }
    }

    @Test
    fun idsFollowTheFormatAndNamesDoNotRepeat() {
        assertTrue(courts.keys.all { it.matches(Regex("losa-[a-z0-9-]+")) })
        val names = courts.values.map { it.name!!.lowercase() }
        assertEquals("Nombres repetidos", names.size, names.toSet().size)
    }

    @Test
    fun everyCourtSaysIfItHasLighting() {
        // Sin el dato, la app mostraría "Sin iluminación" aunque no se sepa.
        val missing = courts.filterValues { it.hasLighting == null }.keys

        assertTrue("Losas sin dato de iluminación: $missing", missing.isEmpty())
    }

    @Test
    fun theOriginalCourtsKeepTheirIds() {
        // Los partidos guardan el id de la losa: estos no pueden cambiar.
        val original = listOf(
            "losa-umacollo", "losa-selva-alegre", "losa-cayma", "losa-zamacola",
            "losa-melgar", "losa-paucarpata", "losa-bustamante", "losa-sachaca",
        )
        assertTrue(courts.keys.containsAll(original))
    }
}
