package com.ingsis.language

import com.ingsis.language.languages.LanguageRegistry
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mockito
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.http.MediaType
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Los logs de cada pedido, con su `requestId` y su contexto, que en texto van entre corchetes. Todos en INFO, el
 * nivel con el que corre el servicio: cada pedido deja la línea de [com.ingsis.language.observability.AccessLogFilter]
 * y una con lo que respondió, aunque haya salido bien.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension::class)
class RequestIdTest(
    @Autowired private val mockMvc: MockMvc,
) {
    @MockitoSpyBean
    private lateinit var registry: LanguageRegistry

    private fun post(
        path: String,
        code: String,
        authenticated: Boolean = true,
    ) = mockMvc.post(path) {
        if (authenticated) with(asSnippetService())
        header("X-Request-Id", "abc-123")
        contentType = MediaType.APPLICATION_JSON
        content = """{"code": "$code", "language": "printscript", "version": "1.1"}"""
    }

    private fun CapturedOutput.logLine(message: String) = out.lines().single { it.endsWith(message) }

    private fun CapturedOutput.line(text: String) = out.lines().single { text in it }

    @Test
    fun `la respuesta lleva el id del pedido`() {
        post("/validate", "println(1);").andExpect { header { string("X-Request-Id", "abc-123") } }
    }

    @Test
    fun `cada pedido deja una linea al llegar, con para que es, y otra al responder`(output: CapturedOutput) {
        post("/validate", "println(1);")

        assertTrue("requestId=abc-123" in output.line("→ Llega POST /validate: validar un código"))
        val response = output.line("← Responde 200 (")
        listOf("requestId=abc-123", "method=POST", "path=/validate", "status=200", "durationMs=").forEach {
            assertTrue(it in response, response)
        }
        val order = listOf("→ Llega POST", "El código es válido", "← Responde").map { output.out.indexOf(it) }
        assertEquals(order.sorted(), order, "se loguean en el orden en que pasan")
    }

    @Test
    fun `un pedido rechazado por el token tambien queda en el log`(output: CapturedOutput) {
        post("/validate", "println(1);", authenticated = false)

        assertTrue("requestId=abc-123" in output.line("← Responde 401 ("))
    }

    @Test
    fun `el health check no se loguea`(output: CapturedOutput) {
        mockMvc.get("/actuator/health")

        assertTrue(output.out.lines().none { "/actuator/health" in it && ("→ Llega" in it || "← Responde" in it) })
    }

    @Test
    fun `un codigo valido queda en el log`(output: CapturedOutput) {
        post("/validate", "println(1);")

        val line = output.logLine("El código es válido")
        listOf("requestId=abc-123", "language=printscript", "errors=0").forEach { assertTrue(it in line, line) }
    }

    @Test
    fun `un codigo invalido queda en el log con cuantos errores tiene, sin el codigo`(output: CapturedOutput) {
        post("/validate", "let x: number = ;")

        val line = output.logLine("El código no es válido (1 errores)")
        listOf("requestId=abc-123", "language=printscript", "version=1.1", "errors=1").forEach { assertTrue(it in line, line) }
        assertTrue("let x" !in output.out)
    }

    @Test
    fun `el linteo queda en el log con cuantas reglas no cumple`(output: CapturedOutput) {
        post("/lint", "println(1);")

        val line = output.logLine("El código cumple las reglas de lint")
        listOf("requestId=abc-123", "errors=0").forEach { assertTrue(it in line, line) }
    }

    @Test
    fun `el formateo queda en el log`(output: CapturedOutput) {
        post("/format", "println(1);")

        val line = output.logLine("El código ya estaba formateado")
        listOf("requestId=abc-123", "rules=0").forEach { assertTrue(it in line, line) }
    }

    @Test
    fun `un error inesperado queda en ERROR con el id del pedido y responde 500`(output: CapturedOutput) {
        Mockito.doThrow(IllegalStateException("se rompió")).`when`(registry).runnerFor(anyString(), anyString())

        post("/validate", "println(1);").andExpect { status { isInternalServerError() } }

        assertTrue("requestId=abc-123" in output.logLine("Falló un pedido por un error inesperado"))
        val line = output.line("← Responde 500 (")
        assertTrue("WARN" in line, line)
    }
}
