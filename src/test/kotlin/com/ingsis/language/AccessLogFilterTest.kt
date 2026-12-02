package com.ingsis.language

import com.ingsis.language.observability.AccessLogFilter
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.extension.ExtendWith
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse
import kotlin.test.assertTrue

/** La línea de cada pedido cuando el servicio falla: los 5xx van en WARN, y una excepción que se escapa cuenta como 500. */
@ExtendWith(OutputCaptureExtension::class)
class AccessLogFilterTest {
    private val request = MockHttpServletRequest("GET", "/version").apply { queryString = "detalle=true" }

    private fun CapturedOutput.accessLine() = out.lines().single { "GET /version?detalle=true -> " in it }

    @Test
    fun `un 5xx queda en WARN`(output: CapturedOutput) {
        AccessLogFilter().doFilter(request, MockHttpServletResponse()) { _, response -> (response as MockHttpServletResponse).status = 503 }

        val line = output.accessLine()
        assertTrue("WARN" in line && "-> 503 (" in line, line)
    }

    @Test
    fun `una excepcion que se escapa se loguea como 500 y sigue subiendo`(output: CapturedOutput) {
        assertThrows<IllegalStateException> {
            AccessLogFilter().doFilter(request, MockHttpServletResponse()) { _, _ -> throw IllegalStateException("se rompió") }
        }

        val line = output.accessLine()
        assertTrue("WARN" in line && "-> 500 (" in line, line)
    }
}
