package app.aura

import com.dylibso.chicory.runtime.Instance
import com.dylibso.chicory.wasm.Parser
import java.util.concurrent.ConcurrentHashMap

/**
 * T1 级 WASM 二进制运行时（Chicory 纯 JVM 解释执行）：
 * - wasm 是内存沙箱字节码——读写不出自己的线性内存，天然摸不到 App 数据
 * - v1 契约：导出函数仅数值参数/返回值（i32/i64/f32/f64 按 long 传递）
 * - 指令无原生执行，Android 不拦；宿主侧加指令预算与线程超时
 */
object AuraWasmRuntime {

    private val instances = ConcurrentHashMap<String, Instance>()

    fun load(key: String, bytes: ByteArray) {
        instances[key] = runCatching {
            Instance.builder(Parser.parse(bytes)).build()
        }.getOrElse { error ->
            throw IllegalArgumentException("WASM 模块加载失败：${error.message}")
        }
    }

    fun unload(key: String) {
        instances.remove(key)
    }

    fun hasFunction(key: String, function: String): Boolean {
        val instance = instances[key] ?: return false
        return runCatching {
            instance.export(function)
            true
        }.getOrDefault(false)
    }

    /** 调用导出函数，全部参数/返回按 long 传递。 */
    fun call(key: String, function: String, args: LongArray, timeoutMillis: Long = 5000): Long {
        val instance = instances[key] ?: throw IllegalStateException("WASM 模块未加载")
        val exported = runCatching { instance.export(function) }.getOrElse {
            throw IllegalArgumentException("WASM 模块没有导出函数 $function")
        }
        val future = java.util.concurrent.Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "aura-wasm").apply { isDaemon = true }
        }.submit<Long> {
            val results = exported.apply(*args)
            results?.firstOrNull() ?: 0L
        }
        return runCatching { future.get(timeoutMillis, java.util.concurrent.TimeUnit.MILLISECONDS) }
            .getOrElse { throw IllegalStateException("WASM 执行超时或失败：${it.message}") }
    }
}
