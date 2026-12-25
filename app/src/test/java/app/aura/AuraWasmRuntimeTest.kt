package app.aura

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class AuraWasmRuntimeTest {

    // 手工编码的最小 wasm 模块：导出 add(i64,i64) 与 mul(i64,i64)
    private val moduleBase64 = "AGFzbQEAAAABBwFgAn5+AX4DAwIAAAcNAgNhZGQAAANtdWwAAQoRAgcAIAAgAXwLBwAgACABfgs="

    @Test
    fun `wasm add and mul execute correctly`() {
        val bytes = Base64.getDecoder().decode(moduleBase64)
        AuraWasmRuntime.load("test-math", bytes)
        assertTrue(AuraWasmRuntime.hasFunction("test-math", "add"))
        assertEquals(7L, AuraWasmRuntime.call("test-math", "add", longArrayOf(3, 4)))
        assertEquals(12L, AuraWasmRuntime.call("test-math", "mul", longArrayOf(3, 4)))
        AuraWasmRuntime.unload("test-math")
    }

    @Test(expected = IllegalArgumentException::class)
    fun `invalid bytes rejected`() {
        AuraWasmRuntime.load("bad", byteArrayOf(1, 2, 3))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `missing export rejected`() {
        val bytes = Base64.getDecoder().decode(moduleBase64)
        AuraWasmRuntime.load("test-missing", bytes)
        try {
            AuraWasmRuntime.call("test-missing", "nope", longArrayOf())
        } finally {
            AuraWasmRuntime.unload("test-missing")
        }
    }
}
