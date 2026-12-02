package com.ingsis.language.observability

/**
 * Para qué sirve un endpoint, en palabras: lo que dicen los logs al lado del método y la ruta, para que se lean
 * sin conocer la API. [path] es la ruta con sus variables entre llaves, como en los controllers.
 */
class Route(
    private val method: String,
    path: String,
    val description: String,
) {
    private val pattern = Regex(path.replace(Regex("\\{[^}]+}"), "[^/]+"))

    fun matches(
        method: String,
        path: String,
    ) = method == this.method && pattern.matches(path)
}

/** La descripción de la primera ruta que coincide, o null si ninguna. */
fun List<Route>.describe(
    method: String,
    path: String,
): String? = firstOrNull { it.matches(method, path) }?.description

/** Los endpoints de este servicio. */
val ROUTES =
    listOf(
        Route("POST", "/validate", "validar un código"),
        Route("POST", "/lint", "lintear un código"),
        Route("POST", "/format", "formatear un código"),
        Route("POST", "/run", "correr un código"),
        Route("GET", "/version", "consultar la versión del parser"),
        Route("GET", "/execution", "abrir una ejecución (WebSocket)"),
    )
