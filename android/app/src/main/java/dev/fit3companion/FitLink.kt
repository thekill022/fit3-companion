package dev.fit3companion

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.os.SystemClock
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import java.util.zip.CRC32

/**
 * Writes small files to the watch over its Bluetooth file service (RFCOMM, the protocol in fit3-toolkit's
 * docs/protocol.md). Needs the watch to run a fit3-toolkit package with its Bluetooth patches.
 * Only the newest pending file is sent: older scenes are dropped while a transfer runs.
 */
class FitLink(context: Context, private val onStatus: (String) -> Unit) {
    private val ctx = context.applicationContext
    private val worker = Executors.newSingleThreadExecutor()
    private val watchdog = Executors.newSingleThreadScheduledExecutor()
    private val pending = AtomicReference<Pair<String, ByteArray>?>(null)
    @Volatile private var busy = false
    private var lastSend = 0L

    fun send(path: String, data: ByteArray) {
        pending.set(path to data)
        synchronized(this) {
            if (busy) return
            busy = true
        }
        worker.execute { drain() }
    }

    fun close() {
        worker.shutdownNow()
        watchdog.shutdownNow()
    }

    private fun drain() {
        try {
            while (true) {
                val wait = MIN_GAP_MS - (SystemClock.elapsedRealtime() - lastSend)
                if (wait > 0) Thread.sleep(wait)
                val job = pending.getAndSet(null) ?: break
                try {
                    writeWithRetry(job.first, job.second)
                    onStatus("Jam: terkirim ${SimpleClock.now()}")
                } catch (e: Exception) {
                    onStatus("Jam: gagal (${e.message ?: e.javaClass.simpleName})")
                }
                lastSend = SystemClock.elapsedRealtime()
            }
        } catch (_: InterruptedException) {
        } finally {
            synchronized(this) { busy = false }
            if (pending.get() != null && !worker.isShutdown) send(pending.get()!!.first, pending.get()!!.second)
        }
    }

    private fun writeWithRetry(path: String, data: ByteArray) {
        try {
            write(path, data)
        } catch (e: IOException) {
            Thread.sleep(500)
            write(path, data)
        }
    }

    @SuppressLint("MissingPermission")
    private fun findWatch(): BluetoothDevice {
        val adapter = (ctx.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
            ?: throw IOException("Bluetooth tidak ada")
        if (!adapter.isEnabled) throw IOException("Bluetooth mati")
        return adapter.bondedDevices.firstOrNull { (it.name ?: "").contains("Fit3", ignoreCase = true) }
            ?: throw IOException("Galaxy Fit3 belum di-pair")
    }

    @SuppressLint("MissingPermission")
    private fun connect(dev: BluetoothDevice): BluetoothSocket {
        return try {
            dev.createInsecureRfcommSocketToServiceRecord(SPP_UUID).also { it.connect() }
        } catch (first: IOException) {
            // the service record is not always found: channel 29 directly
            try {
                val m = dev.javaClass.getMethod("createInsecureRfcommSocket", Int::class.javaPrimitiveType)
                (m.invoke(dev, CHANNEL) as BluetoothSocket).also { it.connect() }
            } catch (_: Exception) {
                throw first
            }
        }
    }

    private fun write(path: String, data: ByteArray) {
        val sock = connect(findWatch())
        // a stuck read would block forever: close the socket after 12 s whatever happens
        val guard: ScheduledFuture<*> = watchdog.schedule({ try { sock.close() } catch (_: IOException) {} }, 12, TimeUnit.SECONDS)
        var after320 = false
        try {
            val out = sock.outputStream
            val inp = sock.inputStream
            fun cmd(s: String, want: String) {
                out.write(s.toByteArray(Charsets.US_ASCII)); out.flush()
                val got = readExact(inp, want.length)
                if (got != want) throw IOException("jam menjawab '$got' untuk '${s.take(3)}'")
            }
            Thread.sleep(150)
            cmd("300", "300")
            cmd("33bin,$path,${data.size}", "330")
            val crc = CRC32().apply { update(data) }.value.toInt()
            out.write(ByteBuffer.allocate(data.size + 4).order(ByteOrder.LITTLE_ENDIAN).put(data).putInt(crc).array())
            out.flush()
            val ack = readExact(inp, 3)
            if (ack != "310") throw IOException("blok ditolak: '$ack'")
            cmd("32", "320")
            after320 = true
            Thread.sleep(250)
            out.write("34".toByteArray(Charsets.US_ASCII)); out.flush()
            readExact(inp, 3) // "340"; some sessions close right after 320: not an error
        } catch (e: IOException) {
            if (after320) return // the file is complete once the watch said 320
            throw e
        } finally {
            guard.cancel(false)
            try { sock.close() } catch (_: IOException) {}
        }
    }

    private fun readExact(inp: InputStream, n: Int): String {
        val buf = ByteArray(n)
        var got = 0
        while (got < n) {
            val r = inp.read(buf, got, n - got)
            if (r < 0) throw IOException("EOF")
            got += r
        }
        return String(buf, Charsets.US_ASCII)
    }

    companion object {
        private val SPP_UUID: UUID = UUID.fromString("db764ac8-4b08-7f25-aafe-59d03c27bae3")
        private const val CHANNEL = 29
        private const val MIN_GAP_MS = 1500L
    }
}

object SimpleClock {
    fun now(): String = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(java.util.Date())
}
