package com.pdfallrounder.app.devtools

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.Process
import android.os.RemoteException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Main-process side of the regex worker. Binds [RegexWorkerService] (process `:regex`), sends one
 * request at a time and waits up to [replyTimeoutMs] for the answer. On timeout, cancellation or a
 * stuck result it kills the worker process by pid, so a runaway pattern cannot keep a core busy; the
 * next request rebinds. All state is touched on the main thread only.
 */
class RegexWorkerClient(
    context: Context,
    private val replyTimeoutMs: Long = 2_000,
    private val connectTimeoutMs: Long = 10_000,
) : RegexRunner {
    private class Pending(val id: Int) {
        val reply = CompletableDeferred<android.os.Bundle>()
        var sent = false
        var answered = false
    }

    private val app = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private var connection: ServiceConnection? = null
    private var worker: Messenger? = null
    private var workerPid = -1
    private var replyTo: Messenger? = null
    private var generation = 0
    private var connecting: CompletableDeferred<Boolean>? = null

    /** Completes when a killed worker's binder has died, so a rebind does not land on the dying process. */
    private var dying: CompletableDeferred<Unit>? = null
    private var dyingBinder: IBinder? = null

    private var nextId = 0
    private var pending: Pending? = null
    private var closed = false

    override suspend fun run(pattern: String, flags: Set<RegexFlag>, text: String): RegexResponse =
        withContext(Dispatchers.Main.immediate) {
            if (closed) return@withContext RegexResponse.Failed
            if (text.length > RegexTester.MAX_REGEX_TEXT_CHARS) {
                return@withContext RegexResponse.Rejected(ErrorKind.TOO_LARGE)
            }
            cancelPending()
            val req = Pending(++nextId)
            pending = req
            try {
                if (!connect()) return@withContext RegexResponse.Failed
                if (pending !== req) throw CancellationException("Superseded by a newer request")
                val target = worker
                val reply = replyTo
                if (target == null || reply == null) return@withContext RegexResponse.Failed
                req.sent = true
                try {
                    target.send(
                        Message.obtain(null, RegexWire.MSG_RUN).also {
                            it.data = RegexWire.request(req.id, pattern, flags, text)
                            it.replyTo = reply
                        },
                    )
                } catch (e: RemoteException) {
                    lost()
                    return@withContext RegexResponse.Failed
                }
                val answer = withTimeoutOrNull(replyTimeoutMs) { req.reply.await() }
                if (answer == null) {
                    killWorker()
                    return@withContext RegexResponse.TimedOut
                }
                val response = RegexWire.readResponse(answer)
                if (response is RegexResponse.Done && (response.run.timedOut || response.run.busy)) {
                    // The worker still has a runaway matcher thread; only killing the process stops it.
                    killWorker()
                    if (response.run.busy) return@withContext RegexResponse.TimedOut
                }
                response
            } catch (e: CancellationException) {
                if (pending === req && req.sent && !req.answered) killWorker()
                throw e
            } finally {
                if (pending === req) pending = null
            }
        }

    override fun close() {
        closed = true
        cancelPending()
        teardown()
    }

    private fun cancelPending() {
        val p = pending ?: return
        pending = null
        if (p.sent && !p.answered) killWorker()
        p.reply.cancel()
    }

    private suspend fun connect(): Boolean {
        if (worker != null && connecting?.isCompleted == true) return true
        dying?.let { signal ->
            withTimeoutOrNull(DEATH_WAIT_MS) { signal.await() }
            if (dying === signal) {
                dying = null
                dyingBinder = null
            }
        }
        var wait = connecting
        if (wait == null) {
            wait = CompletableDeferred()
            connecting = wait
            startBind(wait)
        }
        val ok = withTimeoutOrNull(connectTimeoutMs) { wait.await() }
        if (ok != true) {
            if (connecting === wait) teardown()
            return false
        }
        return true
    }

    private fun startBind(wait: CompletableDeferred<Boolean>) {
        val gen = ++generation
        val handler = Handler(Looper.getMainLooper()) { msg ->
            if (gen == generation) onReply(msg)
            true
        }
        replyTo = Messenger(handler)
        val conn = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                if (connection !== this || service == null) return
                val target = Messenger(service)
                worker = target
                try {
                    service.linkToDeath(IBinder.DeathRecipient { mainHandler.post { onBinderDied(service) } }, 0)
                    target.send(Message.obtain(null, RegexWire.MSG_HELLO).also { it.replyTo = replyTo })
                } catch (e: RemoteException) {
                    lost()
                }
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                if (connection === this) lost()
            }

            override fun onBindingDied(name: ComponentName?) {
                if (connection === this) lost()
            }

            override fun onNullBinding(name: ComponentName?) {
                if (connection === this) lost()
            }
        }
        connection = conn
        val bound = try {
            app.bindService(Intent(app, RegexWorkerService::class.java), conn, Context.BIND_AUTO_CREATE)
        } catch (e: SecurityException) {
            false
        }
        if (!bound) {
            teardown()
            wait.complete(false)
        }
    }

    private fun onReply(msg: Message) {
        when (msg.what) {
            RegexWire.MSG_HELLO_REPLY -> {
                workerPid = RegexWire.readPid(msg.data)
                connecting?.complete(workerPid > 0)
            }
            RegexWire.MSG_RUN_REPLY -> {
                val p = pending ?: return
                if (RegexWire.readId(msg.data) == p.id) {
                    p.answered = true
                    p.reply.complete(msg.data)
                }
            }
        }
    }

    private fun onBinderDied(binder: IBinder) {
        if (dyingBinder === binder) dying?.complete(Unit)
        if (worker?.binder === binder) lost()
    }

    /** The worker vanished by itself: fail whatever waits on it and forget the connection. */
    private fun lost() {
        pending?.let {
            it.answered = true
            it.reply.complete(android.os.Bundle())
        }
        connecting?.complete(false)
        teardown()
    }

    private fun killWorker() {
        val pid = workerPid
        if (pid > 0 && pid != Process.myPid()) {
            dying = CompletableDeferred()
            dyingBinder = worker?.binder
            Process.killProcess(pid)
        }
        teardown()
    }

    private fun teardown() {
        generation++
        connection?.let {
            try {
                app.unbindService(it)
            } catch (e: IllegalArgumentException) {
                // Already unbound.
            }
        }
        connection = null
        worker = null
        replyTo = null
        workerPid = -1
        connecting = null
    }

    private companion object {
        const val DEATH_WAIT_MS = 1_000L
    }
}
