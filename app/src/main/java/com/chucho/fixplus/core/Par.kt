package com.chucho.fixplus.core

import java.util.concurrent.Executors
import java.util.concurrent.Future
import kotlin.math.max
import kotlin.math.min

/** Splits per-row image work across every CPU core. Never call rows() from inside a rows() block. */
object Par {
    private val threads = max(1, Runtime.getRuntime().availableProcessors())
    private val pool = Executors.newFixedThreadPool(threads) { r -> Thread(r, "chucho-par").apply { isDaemon = true } }

    fun rows(count: Int, block: (from: Int, to: Int) -> Unit) {
        if (count <= 0) return
        if (threads == 1 || count < 96) { block(0, count); return }
        val chunks = min(threads * 2, count)
        val step = (count + chunks - 1) / chunks
        val jobs = ArrayList<Future<*>>(chunks)
        var a = 0
        while (a < count) {
            val from = a
            val to = min(count, a + step)
            jobs.add(pool.submit(Runnable { block(from, to) }))
            a = to
        }
        for (j in jobs) j.get()
    }
}
