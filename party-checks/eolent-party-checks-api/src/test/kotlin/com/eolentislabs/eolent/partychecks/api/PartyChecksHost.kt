package com.eolentislabs.eolent.partychecks.api

import com.eolentislabs.eolent.kernel.security.Caller
import com.eolentislabs.eolent.kernel.security.PrincipalKind
import com.eolentislabs.eolent.web.platform.OwnTokenIssuer
import com.sun.net.httpserver.HttpServer
import org.springframework.boot.SpringBootConfiguration
import org.springframework.boot.autoconfigure.EnableAutoConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.web.servlet.client.RestTestClient
import org.testcontainers.containers.JdbcDatabaseContainer
import org.testcontainers.mysql.MySQLContainer
import org.testcontainers.postgresql.PostgreSQLContainer
import java.net.InetSocketAddress
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors

/**
 * A clock the tests move: the jobs and the checks read it. It starts at the real time, because the tokens the platform issues with
 * it are checked against the real one, and only moves forward.
 */
class TestClock : Clock() {
    @Volatile private var now: Instant = Instant.now()

    override fun getZone(): ZoneId = ZoneOffset.UTC

    override fun withZone(zone: ZoneId?): Clock = this

    override fun instant(): Instant = now

    fun advance(by: Duration) {
        now = now.plus(by)
    }
}

/** The host of the tests: Boot with every Eolent auto-configuration on the classpath (the platform modules, Parties and Party checks). */
@SpringBootConfiguration(proxyBeanMethods = false)
@EnableAutoConfiguration
open class PartyChecksHost {
    @Bean
    open fun testClock(): Clock = TestClock()
}

/** The database of this run: -Peolent.db=postgres:18 (or mysql:9.7). */
object PartyChecksDatabase {
    private val image: String = System.getProperty("eolent.db")?.takeIf { it.isNotBlank() } ?: "postgres:18"

    private val container: JdbcDatabaseContainer<*> by lazy {
        val db: JdbcDatabaseContainer<*> =
            when {
                image.startsWith("postgres:") -> PostgreSQLContainer(image)
                image.startsWith("mysql:") -> MySQLContainer(image)
                else -> error("Unknown database image $image")
            }
        db.also { it.start() }
    }

    fun register(registry: DynamicPropertyRegistry) {
        registry.add("spring.datasource.url") { container.jdbcUrl }
        registry.add("spring.datasource.username") { container.username }
        registry.add("spring.datasource.password") { container.password }
    }
}

/** A recorded answer of a register (`src/test/resources/recorded`). */
fun recorded(path: String): String =
    checkNotNull(PartyChecksHost::class.java.getResource("/recorded/$path")) { "No recorded file $path." }.readText()

/** What the fake register answers a request with. */
class Reply(
    val body: String = "",
    val status: Int = 200,
    val delayMillis: Long = 0,
)

/** Stands for VIES and ARES on loopback: no test calls a real register. */
object FakeRegisters {
    /** Every request, as path. */
    val requests = CopyOnWriteArrayList<String>()

    @Volatile var vies: (String) -> Reply = { Reply(status = SERVICE_UNAVAILABLE) }

    @Volatile var ares: (String) -> Reply = { Reply(status = SERVICE_UNAVAILABLE) }

    private val server: HttpServer =
        HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            executor = Executors.newCachedThreadPool { Thread(it).apply { isDaemon = true } }
            createContext("/") { exchange ->
                val path = exchange.requestURI.path
                requests += path
                val reply =
                    when {
                        path.startsWith("/vies/ms/") -> vies(path.removePrefix("/vies/ms/").replace("/vat/", ""))
                        path.startsWith("/ares/ekonomicke-subjekty/") -> ares(path.substringAfterLast('/'))
                        else -> Reply(status = NOT_FOUND)
                    }
                Thread.sleep(reply.delayMillis)
                val bytes = reply.body.toByteArray()
                exchange.responseHeaders.add("Content-Type", "application/json")
                exchange.sendResponseHeaders(reply.status, if (bytes.isEmpty()) -1 else bytes.size.toLong())
                exchange.responseBody.use { it.write(bytes) }
            }
            start()
        }

    val port: Int get() = server.address.port

    fun url(path: String): String = "http://127.0.0.1:$port/$path"

    fun calls(provider: String): Int = requests.count { it.startsWith("/$provider/") }

    private const val NOT_FOUND = 404
    private const val SERVICE_UNAVAILABLE = 503
}

/** The answer of a call: the status, the JSON body as a map. */
class Answer(
    val status: Int,
    val body: Map<*, *>,
    val etag: String?,
) {
    val items: List<Map<*, *>> get() = (body["items"] as? List<*>).orEmpty().map { it as Map<*, *> }
    val codes: List<String?> get() = (body["errors"] as? List<*>)?.map { (it as Map<*, *>)["code"] as String? }.orEmpty()

    fun id(): String = body["id"] as String
}

/** Calls the host as one principal. */
class PrincipalCaller(
    private val client: RestTestClient,
    private val token: String?,
) {
    fun call(
        method: String,
        uri: String,
        body: Any? = null,
        etag: String? = null,
        patch: Boolean = false,
    ): Answer {
        val spec = client.method(HttpMethod.valueOf(method)).uri(uri)
        token?.let { spec.header(HttpHeaders.AUTHORIZATION, "Bearer $it") }
        etag?.let { spec.header(HttpHeaders.IF_MATCH, it) }
        val request =
            if (body != null) {
                spec
                    .contentType(
                        if (patch) MediaType.parseMediaType("application/merge-patch+json") else MediaType.APPLICATION_JSON,
                    ).body(body)
            } else {
                spec
            }
        val result = request.exchange().returnResult(Map::class.java)
        return Answer(result.status.value(), result.responseBody ?: emptyMap<Any, Any>(), result.responseHeaders.eTag)
    }

    fun get(uri: String) = call("GET", uri)

    fun post(
        uri: String,
        body: Any? = null,
    ) = call("POST", uri, body)
}

object Principals {
    val TENANT: UUID = UUID.fromString("6b1f0f7e-3b0e-4b8c-8f6f-1a2d6f7c9e10")
    val TENANT_B: UUID = UUID.fromString("6b1f0f7e-3b0e-4b8c-8f6f-1a2d6f7c9e11")
    const val ADMINISTRATOR = "0192f000-0000-7000-8000-00000000000a"
    const val NOBODY = "0192f000-0000-7000-8000-00000000000b"
    const val ADMINISTRATOR_B = "0192f000-0000-7000-8000-00000000000c"

    fun token(
        tokens: OwnTokenIssuer,
        principal: String,
        tenant: UUID = TENANT,
    ): String = tokens.issue(Caller(PrincipalKind.USER, UUID.fromString(principal), tenant))
}
