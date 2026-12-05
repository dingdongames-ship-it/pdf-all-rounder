package com.pdfallrounder.app.devtools

import android.app.Service
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Message
import android.os.Messenger
import android.os.Process
import android.os.RemoteException

/**
 * Runs [RegexTester] in the separate `:regex` process. Android's regex engine ignores interrupts, so a
 * runaway pattern keeps a core busy until its process dies; the client kills this process on timeout.
 * [RegexTester.run] must never be called from the main process.
 */
class RegexWorkerService : Service() {
    private var thread: HandlerThread? = null
    private var messenger: Messenger? = null

    override fun onCreate() {
        super.onCreate()
        val t = HandlerThread("regex-worker").also { it.start() }
        thread = t
        messenger = Messenger(Handler(t.looper) { handle(it) })
    }

    override fun onBind(intent: Intent?): IBinder? = messenger?.binder

    override fun onDestroy() {
        thread?.quitSafely()
        super.onDestroy()
    }

    private fun handle(msg: Message): Boolean {
        val reply = msg.replyTo ?: return true
        when (msg.what) {
            RegexWire.MSG_HELLO -> send(reply, RegexWire.MSG_HELLO_REPLY, RegexWire.hello(Process.myPid()))
            RegexWire.MSG_RUN -> {
                val id = RegexWire.readId(msg.data)
                val request = RegexWire.readRequest(msg.data)
                val body = if (request == null) {
                    RegexWire.error(id)
                } else {
                    try {
                        RegexWire.success(id, RegexTester.run(request.pattern, request.flags, request.text))
                    } catch (e: DevToolException) {
                        RegexWire.rejected(id, e.kind)
                    } catch (e: Throwable) {
                        RegexWire.error(id)
                    }
                }
                send(reply, RegexWire.MSG_RUN_REPLY, body)
            }
        }
        return true
    }

    private fun send(to: Messenger, what: Int, data: Bundle) {
        try {
            to.send(Message.obtain(null, what).also { it.data = data })
        } catch (e: RemoteException) {
            // The client went away; nothing to do.
        }
    }
}
