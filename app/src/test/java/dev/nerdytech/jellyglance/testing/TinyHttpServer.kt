package dev.nerdytech.jellyglance.testing

import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.net.SocketException
import kotlin.concurrent.thread

/** A canned HTTP/1.1 server on 127.0.0.1 for client tests (no extra test dependencies). */
class TinyHttpServer {
    data class Reply(val code: Int, val body: String = "", val headers: Map<String, String> = emptyMap())
    data class Request(val method: String, val path: String, val headers: Map<String, String>)

    private val socket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    private val routes = mutableMapOf<String, (Request) -> Reply>()
    val requests = java.util.Collections.synchronizedList(mutableListOf<Request>())
    val baseUrl get() = "http://127.0.0.1:${socket.localPort}"

    fun route(path: String, reply: (Request) -> Reply) { routes[path] = reply }
    fun route(path: String, code: Int, body: String = "", headers: Map<String, String> = emptyMap()) = route(path) { Reply(code, body, headers) }

    fun start(): TinyHttpServer {
        thread(isDaemon = true) {
            while (!socket.isClosed) {
                val client = try { socket.accept() } catch (e: SocketException) { break }
                client.use { c ->
                    val reader = BufferedReader(InputStreamReader(c.getInputStream()))
                    val line = reader.readLine() ?: return@use
                    val (method, target) = line.split(" ").let { it[0] to it[1] }
                    val headers = generateSequence { reader.readLine()?.takeIf { it.isNotEmpty() } }
                        .mapNotNull { h -> h.indexOf(':').takeIf { it > 0 }?.let { h.substring(0, it).trim().lowercase() to h.substring(it + 1).trim() } }
                        .toMap()
                    val length = headers["content-length"]?.toIntOrNull() ?: 0
                    if (length > 0) CharArray(length).also { reader.read(it) }
                    val request = Request(method, target.substringBefore('?'), headers)
                    requests += request
                    val reply = routes[request.path]?.invoke(request) ?: Reply(404, """{"message":"Not found"}""")
                    val bytes = reply.body.toByteArray()
                    val head = buildString {
                        append("HTTP/1.1 ${reply.code} X\r\n")
                        append("Content-Type: application/json\r\n")
                        reply.headers.forEach { (k, v) -> append("$k: $v\r\n") }
                        append("Content-Length: ${bytes.size}\r\nConnection: close\r\n\r\n")
                    }
                    c.getOutputStream().apply { write(head.toByteArray()); write(bytes); flush() }
                }
            }
        }
        return this
    }

    fun stop() = socket.close()
}
