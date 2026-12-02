package com.ingsis.language.validation

import com.ingsis.language.languages.LanguageRegistry
import com.ingsis.language.observability.withLogContext
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RestController

data class ValidationRequest(
    val code: String,
    @field:NotBlank val language: String,
    @field:NotBlank val version: String,
)

/** Una regla del lenguaje que el código no cumple. La ubicación es 1-based y puede faltar. */
data class CodeError(
    val rule: String,
    val line: Int?,
    val column: Int?,
)

data class ValidationResult(
    val valid: Boolean,
    val errors: List<CodeError>,
)

/**
 * Un código inválido no es un error del pedido: la respuesta es 200 con `valid = false`.
 * Solo un lenguaje o versión que no existen es un 400.
 */
@RestController
class ValidationController(
    private val registry: LanguageRegistry,
) {
    @PostMapping("/validate")
    fun validate(
        @Valid @RequestBody request: ValidationRequest,
    ): ValidationResult {
        val errors = registry.runnerFor(request.language, request.version).validate(request.code, request.version)
        withLogContext("language" to request.language, "version" to request.version, "errors" to errors.size) {
            if (errors.isEmpty()) log.info("El código es válido") else log.info("El código no es válido ({} errores)", errors.size)
        }
        return ValidationResult(valid = errors.isEmpty(), errors = errors)
    }

    private companion object {
        val log: Logger = LoggerFactory.getLogger(ValidationController::class.java)
    }
}
