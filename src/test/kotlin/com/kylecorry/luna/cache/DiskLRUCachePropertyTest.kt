package com.kylecorry.luna.cache

import com.kylecorry.luna.serialization.TextSerializer
import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.edgeCaseInt
import com.kylecorry.lynx.everySample
import com.kylecorry.lynx.system
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.nio.file.Files
import kotlin.random.Random

/**
 * The cache which keeps values in files.
 * Generated: random sequences of operations on a few keys, run faster than the clock which stamps the
 * files advances. The cache is compared to a model.
 */
class DiskLRUCachePropertyTest {

    @TempDir
    lateinit var root: File

    private sealed interface Operation {
        data class Put(val key: String, val value: String) : Operation
        data class Get(val key: String) : Operation
        data class Peek(val key: String) : Operation
        data class Invalidate(val key: String) : Operation
        data object Clear : Operation
    }

    // Few keys, so they are often reused and evicted
    private val keys = listOf("a", "b", "c", "d")

    private fun Random.put() = Operation.Put(keys.random(this), edgeCaseInt().toString())

    // Puts are the most common, so the cache is usually full
    private fun Random.operation(): Operation {
        return when (nextInt(10)) {
            0, 1, 2, 3 -> put()
            4, 5 -> Operation.Get(keys.random(this))
            6, 7 -> Operation.Peek(keys.random(this))
            8 -> Operation.Invalidate(keys.random(this))
            else -> Operation.Clear
        }
    }

    // Writes mostly to one or two keys, so that writes to the same key overlap
    private fun Random.writes(): List<Operation> {
        return List(edgeCaseInt(1..12)) {
            when (nextInt(8)) {
                0 -> Operation.Invalidate(keys.take(2).random(this))
                1 -> Operation.Clear
                else -> Operation.Put(keys.take(2).random(this), edgeCaseInt().toString())
            }
        }
    }

    private fun createFolder(): File = Files.createTempDirectory(root.toPath(), "cache").toFile()

    // The cache names each file after its key, so this reads the entries without going through the cache,
    // which would be slow enough for every file to get a different time
    private fun entries(folder: File): Map<String, String> {
        return folder.listFiles().orEmpty().associate { it.name to it.readText() }
    }

    private fun createCache(
        folder: File,
        size: Int? = null,
        scope: CoroutineScope? = null
    ): DiskLRUCache<String, String> {
        return DiskLRUCache(
            baseFolderPath = folder.path,
            size = size,
            async = scope != null,
            asyncScope = scope ?: CoroutineScope(Dispatchers.IO),
            getFilename = { it },
            serializer = TextSerializer()
        )
    }

    @Test
    fun `the cache holds the same entries as an LRU model`() {
        val size = 2
        checkThat(system {
            val folder = createFolder()
            folder to createCache(folder, size)
        })
            // Ordered from least to most recently used
            .behavesLike { LinkedHashMap<String, String>() }
            .underRandomOperations(iterations = 50, steps = 30) { operation() }
            .whenApplying { model, (folder, cache), operation ->
                runBlocking {
                    when (operation) {
                        is Operation.Put -> {
                            cache.put(operation.key, operation.value)
                            model.remove(operation.key)
                            model[operation.key] = operation.value
                            if (model.size > size) model.remove(model.keys.first())
                        }

                        is Operation.Get -> {
                            cache.get(operation.key)
                            model.remove(operation.key)?.let { model[operation.key] = it }
                        }

                        is Operation.Peek -> cache.peek(operation.key)

                        is Operation.Invalidate -> {
                            cache.invalidate(operation.key)
                            model.remove(operation.key)
                        }

                        Operation.Clear -> {
                            cache.clear()
                            model.clear()
                        }
                    }
                    entries(folder) == model
                }
            }
    }

    // Which writes overlap depends on the threads, so a seed may not replay a failure
    @Test
    fun `asynchronous writes leave the cache as if they ran in order`() {
        checkThat(everySample(100, maxShrinks = 0) { writes() }).satisfies { operations ->
            val job = SupervisorJob()
            val folder = createFolder()
            val cache = createCache(folder, scope = CoroutineScope(job + Dispatchers.IO))
            val model = mutableMapOf<String, String>()
            runBlocking {
                operations.forEach { operation ->
                    when (operation) {
                        is Operation.Put -> {
                            cache.put(operation.key, operation.value)
                            model[operation.key] = operation.value
                        }

                        is Operation.Invalidate -> {
                            cache.invalidate(operation.key)
                            model.remove(operation.key)
                        }

                        Operation.Clear -> {
                            cache.clear()
                            model.clear()
                        }

                        else -> error("Not a write")
                    }
                }
                job.children.toList().joinAll()
                entries(folder) == model
            }
        }
    }
}
