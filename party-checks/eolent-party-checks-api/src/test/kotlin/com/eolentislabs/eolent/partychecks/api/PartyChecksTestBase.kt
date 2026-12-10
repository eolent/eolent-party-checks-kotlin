package com.eolentislabs.eolent.partychecks.api

import com.eolentislabs.eolent.kernel.events.SystemComponent
import com.eolentislabs.eolent.kernel.ids.IdGenerator
import com.eolentislabs.eolent.kernel.jobs.JobContext
import com.eolentislabs.eolent.kernel.jobs.JobRegistration
import com.eolentislabs.eolent.kernel.jobs.JobTrigger
import com.eolentislabs.eolent.kernel.manifest.ManifestValue
import com.eolentislabs.eolent.kernel.outbox.OutboxDispatcher
import com.eolentislabs.eolent.kernel.persistence.UnitOfWork
import com.eolentislabs.eolent.kernel.settings.SettingContext
import com.eolentislabs.eolent.kernel.settings.SettingLevel
import com.eolentislabs.eolent.kernel.settings.Settings
import com.eolentislabs.eolent.kernel.tenancy.TenantContext
import com.eolentislabs.eolent.parties.contracts.CompanyLookup
import com.eolentislabs.eolent.partychecks.application.PartyCheckProvider
import com.eolentislabs.eolent.partychecks.application.PartyCheckService
import com.eolentislabs.eolent.partychecks.application.PartyCheckStore
import com.eolentislabs.eolent.web.platform.OwnTokenIssuer
import org.junit.jupiter.api.BeforeEach
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.web.servlet.client.RestTestClient
import java.time.Clock
import java.time.Duration
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

/** One application, one database and fake registers for every test class that needs them. */
@SpringBootTest(classes = [PartyChecksHost::class], webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
abstract class PartyChecksTestBase {
    @Autowired protected lateinit var jdbc: JdbcTemplate

    @Autowired protected lateinit var settings: Settings

    @Autowired protected lateinit var dispatcher: OutboxDispatcher

    @Autowired protected lateinit var tokens: OwnTokenIssuer

    @Autowired protected lateinit var restClient: RestTestClient

    @Autowired private lateinit var jobs: List<JobRegistration>

    @Autowired protected lateinit var store: PartyCheckStore

    @Autowired protected lateinit var unit: UnitOfWork

    @Autowired protected lateinit var ids: IdGenerator

    @Autowired protected lateinit var companies: CompanyLookup

    @Autowired protected lateinit var registers: List<PartyCheckProvider>

    @Autowired private lateinit var clockBean: Clock

    protected val clock: TestClock get() = clockBean as TestClock

    protected val admin: PrincipalCaller get() = PrincipalCaller(restClient, Principals.token(tokens, Principals.ADMINISTRATOR))

    protected val reader: PrincipalCaller get() = PrincipalCaller(restClient, Principals.token(tokens, Principals.NOBODY))

    protected val adminB: PrincipalCaller
        get() = PrincipalCaller(restClient, Principals.token(tokens, Principals.ADMINISTRATOR_B, Principals.TENANT_B))

    @BeforeEach
    fun reset() {
        dispatcher.dispatchDue()
        jdbc.update("delete from partychecks_check")
        jdbc.update("delete from eolent_outbox")
        settings.set("PartyChecks.Vies.BaseAddress", SettingLevel.GLOBAL, ManifestValue.Text(FakeRegisters.url("vies/")))
        settings.set("PartyChecks.Ares.BaseAddress", SettingLevel.GLOBAL, ManifestValue.Text(FakeRegisters.url("ares/")))
        providers("vies,ares")
        listOf("PartyChecks.Recheck.Enabled", "PartyChecks.Recheck.Days").forEach {
            settings.remove(it, SettingLevel.TENANT, SettingContext(Principals.TENANT))
        }
        FakeRegisters.requests.clear()
        FakeRegisters.vies = { Reply(status = SERVICE_UNAVAILABLE) }
        FakeRegisters.ares = { Reply(status = SERVICE_UNAVAILABLE) }
    }

    protected fun providers(value: String) =
        settings.set("PartyChecks.Providers", SettingLevel.TENANT, ManifestValue.Text(value), SettingContext(Principals.TENANT))

    protected fun set(
        name: String,
        value: ManifestValue,
    ) = settings.set(name, SettingLevel.TENANT, value, SettingContext(Principals.TENANT))

    protected fun vies(file: String) {
        FakeRegisters.vies = { Reply(recorded("vies/$file")) }
    }

    protected fun ares(file: String) {
        FakeRegisters.ares = { Reply(recorded("ares/$file")) }
    }

    protected fun calls(provider: String) = FakeRegisters.calls(provider)

    /** Delivers what the outbox holds, as the dispatcher does after a commit: the handlers of the Parties events run now. */
    protected fun deliver() {
        while (dispatcher.dispatchDue() > 0) {
            // Deliver until the outbox is quiet: a handler's own events are delivered too.
        }
    }

    /** A company of Parties made through its API as the administrator, with the numbers given (see [number] for a unique one). */
    protected fun company(
        registrationNumber: String? = null,
        taxNumber: String? = null,
        name: String = "Example Trading ${UUID.randomUUID()}",
        country: String? = "CZ",
    ): Pair<String, String?> {
        val body =
            buildMap<String, Any?> {
                put("name", name)
                put("kind", "legalEntity")
                if (country != null) put("country", country)
                if (registrationNumber != null) put("registrationNumber", registrationNumber)
                if (taxNumber != null) put("taxNumber", taxNumber)
            }
        val created = admin.post("/api/v1/companies", body)
        check(created.status == CREATED) { "The company was not created: ${created.status} ${created.body}" }
        return created.id() to created.etag
    }

    protected fun change(
        id: String,
        etag: String?,
        patch: Map<String, Any?>,
    ): String? {
        val changed = admin.call("PATCH", "/api/v1/companies/$id", patch, etag, patch = true)
        check(changed.status == OK) { "The company was not changed: ${changed.status} ${changed.body}" }
        return changed.etag
    }

    // MySQL keeps a UUID as 16 bytes: the rows show them as the text PostgreSQL gives.
    protected fun rows(): List<Map<String, Any?>> =
        jdbc.queryForList("select * from partychecks_check order by checked_at, id").map { row ->
            row.mapValues { (_, value) -> if (value is ByteArray && value.size == UUID_BYTES) asUuid(value).toString() else value }
        }

    private fun asUuid(bytes: ByteArray): UUID {
        val buffer = java.nio.ByteBuffer.wrap(bytes)
        return UUID(buffer.long, buffer.long)
    }

    /** One attempt of the job [name], as the scheduler runs it. */
    protected fun run(
        name: String,
        tenant: UUID = Principals.TENANT,
        attemptSeconds: Long = ATTEMPT_SECONDS,
    ) {
        val at = clock.instant()
        val context = JobContext(name, UUID.randomUUID(), tenant, at, JobTrigger.SCHEDULE, 1, at.plusSeconds(attemptSeconds)) { false }
        TenantContext.inTenant(tenant) {
            SystemComponent.run(SystemComponent(name, mapOf("x-jobRun" to context.runId.toString()))) {
                jobs.single { it.name == name }.job.run(context)
            }
        }
    }

    /** The use cases with a batch of [batchSize], as a run of a job with that batch would use them. */
    protected fun <T> withBatch(
        batchSize: Int,
        block: (PartyCheckService) -> T,
    ): T {
        val service = PartyCheckService(store, unit, ids, clock, settings, companies, registers, batchSize)
        return TenantContext.inTenant(Principals.TENANT) { block(service) }
    }

    protected fun advance(by: Duration) = clock.advance(by)

    /** A number no earlier test used: eight digits. */
    protected fun number(): String = "%08d".format(sequence.incrementAndGet() + BASE)

    companion object {
        private const val ATTEMPT_SECONDS = 600L
        private const val UUID_BYTES = 16
        private const val SERVICE_UNAVAILABLE = 503
        private const val CREATED = 201
        private const val OK = 200
        private const val BASE = 40_000_000
        private val sequence = AtomicInteger()

        @JvmStatic
        @DynamicPropertySource
        fun properties(registry: DynamicPropertyRegistry) {
            PartyChecksDatabase.register(registry)
            registry.add("eolent.outgoing-addresses.require-https") { "false" }
            registry.add("eolent.outgoing-addresses.exempt[0]") { "127.0.0.1:${FakeRegisters.port}" }
        }
    }
}
