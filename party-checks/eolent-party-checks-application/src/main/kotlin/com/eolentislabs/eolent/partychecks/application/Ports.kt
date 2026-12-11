package com.eolentislabs.eolent.partychecks.application

import com.eolentislabs.eolent.partychecks.domain.PartyCheck
import java.time.Instant
import java.util.UUID

/**
 * What a register answered. A rejection is a result; only a register that could not answer is `unavailable` (PRD N3).
 */
public data class RegisterAnswer(
    /** `valid`, `invalid` or `unavailable`. */
    val result: String,
    val name: String? = null,
    val address: String? = null,
    /** A short reason for `unavailable`, or null. */
    val error: String? = null,
)

/** A register behind one interface (PRD section 3). */
public interface PartyCheckProvider {
    /** `vies` or `ares`. */
    public val name: String

    /**
     * Asks about one number. It never throws for what the register or the network does (an outage, a timeout, an open
     * circuit and a malformed answer are `unavailable`, PRD N1).
     */
    public fun check(number: String): RegisterAnswer
}

/** The place in the list after which a page starts: newest first, the id breaking ties. */
public data class CheckPosition(
    val checkedAt: Instant,
    val id: UUID,
)

/** What the list is filtered by (PRD R3); an empty list is no filter. */
public data class CheckFilter(
    val results: List<String> = emptyList(),
    val companyIds: List<UUID> = emptyList(),
    val providers: List<String> = emptyList(),
)

/** A company and a register, with the place of its newest check in the order the jobs go through them. */
public data class CheckSubject(
    val companyId: UUID,
    val provider: String,
    val position: CheckPosition,
)

/** The checks of the current tenant. */
public interface PartyCheckStore {
    /** Adds a row; it is written when the unit of work commits. */
    public fun add(check: PartyCheck)

    /** Replaces the row with the same id: the erasure of a company's checks. */
    public fun replace(check: PartyCheck)

    /** The newest check of a company with a register, or null. */
    public fun newest(
        companyId: UUID,
        provider: String,
    ): PartyCheck?

    /** The newest check that is not `unavailable` of this company, register and number, or null (R4). */
    public fun newestAnswered(
        companyId: UUID,
        provider: String,
        number: String,
    ): PartyCheck?

    /** All checks of a company: for the erasure, and to pick the newest of each register. */
    public fun ofCompany(companyId: UUID): List<PartyCheck>

    /** A page of the list, newest first, with one item more than [limit] when there is a next page. */
    public fun list(
        filter: CheckFilter,
        after: CheckPosition?,
        limit: Int,
    ): List<PartyCheck>

    /** How many checks the filter selects. */
    public fun count(filter: CheckFilter): Long

    /**
     * At most [limit] of the companies and registers whose newest check is `unavailable` and was made before [before], the
     * longest waiting first, from the position after [after] (W4).
     */
    public fun unavailable(
        before: Instant,
        after: CheckPosition?,
        limit: Int,
    ): List<CheckSubject>

    /**
     * At most [limit] of the companies and registers whose newest check is `valid` or `invalid` and older than [before], the
     * oldest first, from the position after [after] (W5).
     */
    public fun answeredBefore(
        before: Instant,
        after: CheckPosition?,
        limit: Int,
    ): List<CheckSubject>
}
