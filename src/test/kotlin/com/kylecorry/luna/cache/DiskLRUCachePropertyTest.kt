package com.kylecorry.luna.cache

import com.kylecorry.luna.serialization.TextSerializer
import com.kylecorry.lynx.anyElement
import com.kylecorry.lynx.anyInt
import com.kylecorry.lynx.anyList
import com.kylecorry.lynx.anyOf
import com.kylecorry.lynx.anyValue
import com.kylecorry.lynx.anyWeighted
import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.system
import com.kylecorry.lynx.value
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

    private fun anyPut(keys: List<String>) = anyValue {
        Operation.Put(
            key = anyElement(keys).value,
            value = anyInt().value.toString()
        )
    }

    // Puts are the most common, so the cache is usually full
    private fun anyOperation() = anyWeighted(
        4 to anyPut(keys),
        2 to anyValue { Operation.Get(anyElement(keys).value) },
        2 to anyValue { Operation.Peek(anyElement(keys).value) },
        1 to anyValue { Operation.Invalidate(anyElement(keys).value) },
        1 to anyOf(Operation.Clear)
    )

    // Writes mostly to one or two keys, so that writes to the same key overlap
    private fun anyWrite() = anyWeighted(
        6 to anyPut(keys.take(2)),
        1 to anyValue { Operation.Invalidate(anyElement(keys.take(2)).value) },
        1 to anyOf(Operation.Clear)
    )

    // Not simplified, since a failure depends on the threads
    private fun anyWrites() = anyList(anyWrite(), 1..12, maxShrinks = 0)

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
            .underRandomOperations(anyOperation())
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
        checkThat(anyWrites()).satisfies { operations ->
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
