package com.eolentislabs.eolent.partychecks.api

import com.eolentislabs.eolent.data.EolentUnitOfWorkAutoConfiguration
import com.eolentislabs.eolent.data.ModuleSchema
import com.eolentislabs.eolent.http.EolentHttpAutoConfiguration
import com.eolentislabs.eolent.http.EolentHttpClients
import com.eolentislabs.eolent.kernel.ids.IdGenerator
import com.eolentislabs.eolent.kernel.jobs.EolentJob
import com.eolentislabs.eolent.kernel.jobs.JobContext
import com.eolentislabs.eolent.kernel.jobs.JobRegistration
import com.eolentislabs.eolent.kernel.outbox.EventSubscriber
import com.eolentislabs.eolent.kernel.persistence.UnitOfWork
import com.eolentislabs.eolent.kernel.settings.Settings
import com.eolentislabs.eolent.parties.contracts.CompanyLookup
import com.eolentislabs.eolent.partychecks.application.ARES_ADDRESS_SETTING
import com.eolentislabs.eolent.partychecks.application.CompanyChangedSubscriber
import com.eolentislabs.eolent.partychecks.application.CompanyErasedSubscriber
import com.eolentislabs.eolent.partychecks.application.DEFAULT_BATCH
import com.eolentislabs.eolent.partychecks.application.PartyCheckProvider
import com.eolentislabs.eolent.partychecks.application.PartyCheckService
import com.eolentislabs.eolent.partychecks.application.PartyCheckStore
import com.eolentislabs.eolent.partychecks.application.VIES_ADDRESS_SETTING
import com.eolentislabs.eolent.partychecks.infrastructure.AresRegister
import com.eolentislabs.eolent.partychecks.infrastructure.JpaPartyCheckStore
import com.eolentislabs.eolent.partychecks.infrastructure.ViesRegister
import jakarta.persistence.EntityManager
import org.springframework.beans.factory.ObjectProvider
import org.springframework.beans.factory.support.BeanDefinitionRegistry
import org.springframework.boot.autoconfigure.AutoConfiguration
import org.springframework.boot.autoconfigure.AutoConfigurationPackages
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.context.annotation.ImportBeanDefinitionRegistrar
import org.springframework.core.type.AnnotationMetadata
import org.springframework.web.client.RestClient
import java.time.Clock
import java.time.Duration

/**
 * `eolent.party-checks.*`: how long a call to a register may take. The calls are made while the events of the outbox are
 * delivered, so the defaults are short.
 */
@ConfigurationProperties("eolent.party-checks")
public data class PartyChecksProperties(
    /** The longest wait for a register within one attempt of a call. */
    val attemptTimeout: Duration = Duration.ofSeconds(DEFAULT_ATTEMPT_SECONDS),
    /** The longest a call may take with its retries. */
    val totalTimeout: Duration = Duration.ofSeconds(DEFAULT_TOTAL_SECONDS),
    /** The first wait before a retry. */
    val retryDelay: Duration = Duration.ofMillis(DEFAULT_RETRY_MILLIS),
    /** Whether a register that keeps failing is left alone for a while (one circuit for each register). */
    val circuitBreaker: Boolean = true,
    /** How many checks one run of the retry or the re-check makes at most; the next run goes on. */
    val batchSize: Int = DEFAULT_BATCH,
) {
    private companion object {
        const val DEFAULT_ATTEMPT_SECONDS = 5L
        const val DEFAULT_TOTAL_SECONDS = 15L
        const val DEFAULT_RETRY_MILLIS = 500L
    }
}

/** Lets Hibernate find the module's rows next to the application's own entities. */
internal class PartyChecksEntityPackages : ImportBeanDefinitionRegistrar {
    override fun registerBeanDefinitions(
        importingClassMetadata: AnnotationMetadata,
        registry: BeanDefinitionRegistry,
    ) {
        AutoConfigurationPackages.register(registry, "com.eolentislabs.eolent.partychecks.infrastructure")
    }
}

/**
 * The Party checks module: its table (`db/eolent-modules/party_checks`), the clients of VIES and ARES, the handlers of the
 * Parties events, the two jobs and the operations. The jobs run where the jobs module is installed. No register is called
 * until a tenant names one in the setting `PartyChecks.Providers`.
 */
@AutoConfiguration(
    after = [EolentUnitOfWorkAutoConfiguration::class, EolentHttpAutoConfiguration::class],
    afterName = ["com.eolentislabs.eolent.parties.api.PartiesAutoConfiguration"],
)
@EnableConfigurationProperties(PartyChecksProperties::class)
@Import(PartyChecksEntityPackages::class, PartyChecksController::class)
public class PartyChecksAutoConfiguration {
    @Bean
    public fun eolentPartyChecksSchema(): ModuleSchema = ModuleSchema("party_checks")

    @Bean
    @ConditionalOnMissingBean(PartyCheckStore::class)
    public fun eolentPartyCheckStore(em: EntityManager): PartyCheckStore = JpaPartyCheckStore(em)

    // Each register has a client of its own, so a circuit that opens for one never closes the door of the other.
    @Bean
    public fun eolentViesRegister(
        clients: EolentHttpClients,
        properties: PartyChecksProperties,
    ): ViesRegister = ViesRegister(client(clients, "party-checks-vies", VIES_ADDRESS_SETTING, properties))

    @Bean
    public fun eolentAresRegister(
        clients: EolentHttpClients,
        properties: PartyChecksProperties,
    ): AresRegister = AresRegister(client(clients, "party-checks-ares", ARES_ADDRESS_SETTING, properties))

    @Bean
    @ConditionalOnMissingBean
    @Suppress("LongParameterList") // What the use cases need: the platform's services and the ports.
    public fun eolentPartyCheckService(
        store: PartyCheckStore,
        unit: UnitOfWork,
        ids: IdGenerator,
        settings: Settings,
        companies: CompanyLookup,
        providers: List<PartyCheckProvider>,
        clock: ObjectProvider<Clock>,
        properties: PartyChecksProperties,
    ): PartyCheckService =
        PartyCheckService(
            store,
            unit,
            ids,
            clock.getIfAvailable { Clock.systemUTC() },
            settings,
            companies,
            providers,
            properties.batchSize,
        )

    @Bean
    public fun eolentCompanyChangedSubscriber(service: PartyCheckService): EventSubscriber = CompanyChangedSubscriber(service)

    @Bean
    public fun eolentCompanyErasedSubscriber(service: PartyCheckService): EventSubscriber = CompanyErasedSubscriber(service)

    @Bean
    public fun eolentPartyChecksRetry(
        service: PartyCheckService,
        clock: ObjectProvider<Clock>,
    ): JobRegistration = JobRegistration("PartyChecks.Retry", EolentJob { context -> service.retry(stopsAt(context, clock)) })

    @Bean
    public fun eolentPartyChecksRecheck(
        service: PartyCheckService,
        clock: ObjectProvider<Clock>,
    ): JobRegistration = JobRegistration("PartyChecks.Recheck", EolentJob { context -> service.recheck(stopsAt(context, clock)) })

    // A run stops between two companies when the attempt's timeout has passed or it was cancelled; the next run goes on.
    private fun stopsAt(
        context: JobContext,
        clock: ObjectProvider<Clock>,
    ): () -> Boolean = { context.isCancelled || !clock.getIfAvailable { Clock.systemUTC() }.instant().isBefore(context.deadline) }

    private fun client(
        clients: EolentHttpClients,
        name: String,
        setting: String,
        properties: PartyChecksProperties,
    ): RestClient =
        clients.client(name) {
            baseAddressSetting = setting
            checkAddresses = true
            attemptTimeout = properties.attemptTimeout
            totalTimeout = properties.totalTimeout
            retryBackoff = properties.retryDelay
            circuitBreaker = properties.circuitBreaker
        }
}
