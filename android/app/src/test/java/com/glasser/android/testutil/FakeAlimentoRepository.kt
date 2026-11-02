package com.glasser.android.testutil

import com.glasser.android.feature.nutricion.domain.Alimento
import com.glasser.android.feature.nutricion.domain.AlimentoRepository
import com.glasser.android.feature.nutricion.domain.FuenteDeAlimento
import com.glasser.android.feature.nutricion.domain.NuevoAlimento
import com.glasser.android.feature.nutricion.domain.PaginaEnLinea
import com.glasser.android.feature.nutricion.domain.Porcion
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/** Un alimento de una porción base de 100 g con [MACROS_POR_100_G]. */
fun alimentoDePrueba(id: String, nombre: String = "Banana", marca: String? = null, codigo: String? = null) = Alimento(
    id = id,
    nombre = nombre,
    marca = marca,
    codigoBarras = codigo,
    fuente = FuenteDeAlimento.GLOBAL,
    porciones = listOf(Porcion("porcion-$id", "100 g", 10_000, MACROS_POR_100_G, base = true)),
)

/** Los alimentos guardados en memoria. Cada comportamiento de la red se cambia desde el test. */
class FakeAlimentoRepository : AlimentoRepository {

    val guardados = MutableStateFlow<List<Alimento>>(emptyList())
    val deTuPlan = MutableStateFlow<List<Alimento>>(emptyList())
    val usadosAntes = MutableStateFlow<List<Alimento>>(emptyList())

    var alBuscarEnLinea: suspend (texto: String, pagina: Int) -> Result<PaginaEnLinea> =
        { _, pagina -> Result.success(PaginaEnLinea(pagina, hayMas = false)) }
    var alBuscarPorCodigo: suspend (String) -> Result<Alimento> = { Result.failure(IllegalStateException("sin configurar")) }
    var alCrear: suspend (NuevoAlimento) -> Result<Alimento> = { Result.failure(IllegalStateException("sin configurar")) }

    val busquedasEnLinea = mutableListOf<Pair<String, Int>>()
    val codigosPedidos = mutableListOf<String>()
    val creados = mutableListOf<NuevoAlimento>()

    override fun buscar(texto: String): Flow<List<Alimento>> =
        guardados.map { lista -> lista.filter { it.nombre.contains(texto.trim(), ignoreCase = true) } }

    override suspend fun buscarEnLinea(texto: String, pagina: Int): Result<PaginaEnLinea> {
        busquedasEnLinea += texto to pagina
        return alBuscarEnLinea(texto, pagina)
    }

    override suspend fun porCodigoDeBarras(codigo: String): Result<Alimento> {
        codigosPedidos += codigo
        return alBuscarPorCodigo(codigo)
    }

    override fun observarDeTuPlan(): Flow<List<Alimento>> = deTuPlan

    override fun observarUsadosAntes(): Flow<List<Alimento>> = usadosAntes

    override suspend fun crear(alimento: NuevoAlimento): Result<Alimento> {
        creados += alimento
        return alCrear(alimento)
    }
}
