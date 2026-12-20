package com.eolentislabs.eolent.partychecks.application

import com.eolentislabs.eolent.kernel.errors.ErrorCode
import com.eolentislabs.eolent.kernel.errors.NotFoundException
import com.eolentislabs.eolent.kernel.errors.ProblemLocation
import com.eolentislabs.eolent.kernel.errors.ValidationException
import com.eolentislabs.eolent.kernel.errors.ValidationItem
import com.eolentislabs.eolent.kernel.ids.IdGenerator
import com.eolentislabs.eolent.kernel.persistence.UnitOfWork
import com.eolentislabs.eolent.kernel.settings.Settings
import com.eolentislabs.eolent.parties.contracts.CompanyInfo
import com.eolentislabs.eolent.parties.contracts.CompanyLookup
import com.eolentislabs.eolent.partychecks.contracts.PartyCheckEvents
import com.eolentislabs.eolent.partychecks.contracts.PartyCheckInvalidatedData
import com.eolentislabs.eolent.partychecks.domain.CheckProviders
import com.eolentislabs.eolent.partychecks.domain.CheckResults
import com.eolentislabs.eolent.partychecks.domain.PartyCheck
import com.eolentislabs.eolent.partychecks.domain.RegisterNumbers
import java.time.Clock
import java.time.Duration
import java.util.UUID

/** A register that applies to a company and the number it would be asked about. */
internal data class ApplicableCheck(
    val provider: String,
    val number: String,
)

/**
 * What the company screen shows (PRD R2).
 *
 * @property latest the newest check of each register that was ever asked.
 * @property providers the registers *Check now* would ask; empty when none is switched on or applies, or the company is
 *   not active.
 */
public data class CompanyChecks(
    val latest: List<PartyCheck>,
    val providers: List<String>,
)

private const val NAME_LENGTH = 500
private const val ADDRESS_LENGTH = 1000
private const val ERROR_LENGTH = 200
private const val MAX_RECHECK_DAYS = 36500L

/** How many checks one run of the retry or the re-check makes at most, unless the module is configured otherwise. */
public const val DEFAULT_BATCH: Int = 200
private const val ACTIVE = "active"

/** Refused with `PartyChecks.Check.CompanyNotActive`: the company is deactivated or erased (R5). */
private fun notActive(): Nothing =
    throw ValidationException(listOf(ValidationItem(ErrorCode("PartyChecks.Check.CompanyNotActive"), ProblemLocation.Request)))

/**
 * The use cases of the module. Nothing here is thrown back into Parties (PRD N2): the events are handled after the
 * company is saved.
 */
@Suppress("LongParameterList") // The platform's services a use case needs; none is optional.
public class PartyCheckService(
    private val store: PartyCheckStore,
    private val unit: UnitOfWork,
    private val ids: IdGenerator,
    private val clock: Clock,
    private val settings: Settings,
    private val companies: CompanyLookup,
    providers: List<PartyCheckProvider>,
    /** How many checks one run of the retry or the re-check makes at most. */
    private val batchSize: Int = DEFAULT_BATCH,
) {
    private val registers: List<PartyCheckProvider> = providers.toList()

    /**
     * Checks what changed on a company (W1): each register that applies, is switched on and whose newest check of this
     * company has another number. An event that changed neither number does nothing.
     */
    public fun checkChanged(companyId: UUID) {
        val company = activeCompany(companyId) ?: return
        for (check in applicable(company)) {
            if (store.newest(companyId, check.provider)?.number != check.number) check(companyId, check.provider)
        }
    }

    /**
     * *Check now* (W3): every register that applies and is switched on.
     *
     * @throws ValidationException the company is deactivated or erased (R5).
     * @throws NotFoundException there is no such company.
     */
    public fun checkNow(companyId: UUID): CompanyChecks {
        val company = required(companyId)
        if (!isActive(company)) notActive()
        for (check in applicable(company)) check(companyId, check.provider)
        return ofCompany(companyId)
    }

    /** The newest checks of a company, and what *Check now* would ask. */
    public fun ofCompany(companyId: UUID): CompanyChecks {
        val company = required(companyId)
        val latest =
            store
                .ofCompany(companyId)
                .groupBy { it.provider }
                .values
                .map { rows -> rows.maxWith(compareBy<PartyCheck>({ it.checkedAt }, { it.id })) }
                .sortedBy { it.provider }
        val providers = if (isActive(company)) applicable(company).map { it.provider } else emptyList()
        return CompanyChecks(latest, providers)
    }

    /**
     * Checks again the companies whose last result is `unavailable`, the longest waiting first (W4). A run makes at most
     * `batchSize` checks and stops as soon as [shouldStop] says so (the job's deadline or cancellation): what is left waits for
     * the next run, an hour later. A company that is skipped (deactivated, erased, its number gone) makes no check and no row,
     * so the run goes past it and it does not hold up the ones behind it.
     */
    public fun retry(shouldStop: () -> Boolean = { false }) {
        if (switchedOn().isEmpty()) return
        // Only what was waiting when the run began: a company asked now and unavailable again is for the next run.
        val began = clock.instant()
        work(shouldStop) { after, limit -> store.unavailable(began, after, limit) }
    }

    /**
     * Checks again the old results, the oldest first, only when the tenant has switched it on (W5, S2); a run goes as far as
     * [retry]'s does.
     */
    public fun recheck(shouldStop: () -> Boolean = { false }) {
        if (!settings.boolean(RECHECK_ENABLED_SETTING) || switchedOn().isEmpty()) return
        // A value below one day would ask about every company every day: it counts as one day.
        val days = settings.long(RECHECK_DAYS_SETTING).coerceIn(1, MAX_RECHECK_DAYS)
        val before = clock.instant().minus(Duration.ofDays(days))
        work(shouldStop) { after, limit -> store.answeredBefore(before, after, limit) }
    }

    // Goes through the subjects in order, a page at a time from where the last one ended, until batchSize checks were made.
    private fun work(
        shouldStop: () -> Boolean,
        next: (CheckPosition?, Int) -> List<CheckSubject>,
    ) {
        var after: CheckPosition? = null
        var made = 0
        while (made < batchSize) {
            val page = next(after, batchSize)
            if (page.isEmpty()) return
            for (subject in page) {
                if (shouldStop()) return
                if (check(subject.companyId, subject.provider)) made++
                after = subject.position
                if (made >= batchSize) return
            }
        }
    }

    /**
     * Removes the numbers, names, addresses and error texts of an erased company's checks (R5). It runs serializable like the
     * write of a check, so a check that is committing at the same moment is repeated and finds the company erased.
     */
    public fun erase(companyId: UUID) {
        unit.runSerializable { _ -> store.ofCompany(companyId).forEach { store.replace(it.erased()) } }
    }

    // The company is read again here, immediately before the call (R5): in a job a long time may have passed since the
    // list was made, and the number may have changed.
    // True when the register was asked.
    private fun check(
        companyId: UUID,
        provider: String,
    ): Boolean {
        val company = activeCompany(companyId) ?: return false
        val check = applicable(company).firstOrNull { it.provider == provider }
        val register = registers.firstOrNull { it.name == provider }
        if (check == null || register == null) return false
        val answer = register.check(check.number)
        // The row and its event are one transaction, serializable so that two checks that run together cannot both see
        // the old "valid" and publish twice (R4).
        unit.runSerializable { outbox ->
            // The company may have been erased or deactivated while the register was answering: nothing of the answer is kept then.
            if (activeCompany(companyId) == null) return@runSerializable
            val before = store.newestAnswered(companyId, provider, check.number)
            val now = clock.instant()
            val row =
                PartyCheck(
                    id = ids.next(),
                    companyId = companyId,
                    provider = provider,
                    number = check.number,
                    checkedAt = now,
                    result = answer.result,
                    registerName = cut(answer.name, NAME_LENGTH),
                    registerAddress = cut(answer.address, ADDRESS_LENGTH),
                    error = cut(answer.error, ERROR_LENGTH),
                    createdAt = now,
                )
            store.add(row)
            if (row.result == CheckResults.INVALID && before?.result == CheckResults.VALID) {
                outbox.publish(PartyCheckEvents.INVALIDATED, PartyCheckInvalidatedData(row.id, companyId, provider), row.id.toString())
            }
        }
        return true
    }

    private fun applicable(company: CompanyInfo): List<ApplicableCheck> {
        val on = switchedOn()
        val checks = mutableListOf<ApplicableCheck>()
        if (CheckProviders.ARES in on) {
            RegisterNumbers.ares(company.registrationNumber, company.country)?.let { checks += ApplicableCheck(CheckProviders.ARES, it) }
        }
        if (CheckProviders.VIES in on) {
            RegisterNumbers.vies(company.taxNumber, company.country)?.let { checks += ApplicableCheck(CheckProviders.VIES, it) }
        }
        return checks
    }

    // S1: the registers the tenant uses. Empty, set or by default, switches every call off.
    private fun switchedOn(): Set<String> =
        settings
            .string(PROVIDERS_SETTING)
            .split(',')
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
            .toSet()

    private fun required(companyId: UUID): CompanyInfo = companies.get(companyId) ?: throw NotFoundException()

    private fun activeCompany(companyId: UUID): CompanyInfo? = companies.get(companyId)?.takeIf(::isActive)

    private fun isActive(company: CompanyInfo): Boolean = !company.isErased && company.status == ACTIVE

    // Cut at a length without splitting a surrogate pair.
    private fun cut(
        value: String?,
        length: Int,
    ): String? =
        when {
            value == null || value.length <= length -> value
            value[length - 1].isHighSurrogate() -> value.substring(0, length - 1)
            else -> value.substring(0, length)
        }
}
