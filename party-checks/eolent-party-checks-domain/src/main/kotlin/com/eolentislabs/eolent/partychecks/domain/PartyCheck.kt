package com.eolentislabs.eolent.partychecks.domain

import java.time.Instant
import java.util.UUID

/** The registers of version 1 (PRD section 3). */
public object CheckProviders {
    /** The EU VAT number check. */
    public const val VIES: String = "vies"

    /** The Czech business register. */
    public const val ARES: String = "ares"

    /** Every register of version 1. */
    public val ALL: Set<String> = setOf(VIES, ARES)
}

/** What a check found (PRD section 3). */
public object CheckResults {
    /** The register confirms the number. */
    public const val VALID: String = "valid"

    /** The register rejects the number. */
    public const val INVALID: String = "invalid"

    /** The register could not answer. */
    public const val UNAVAILABLE: String = "unavailable"

    /** Every result. */
    public val ALL: Set<String> = setOf(VALID, INVALID, UNAVAILABLE)
}

/**
 * One question to one register about one number of one company, and what it answered (ERD section 3). A row is written
 * once and never changed, except by the erasure of its company.
 */
public data class PartyCheck(
    val id: UUID,
    /** The company in the Parties module. No foreign key: modules do not join (hub ADR 0009). */
    val companyId: UUID,
    /** See [CheckProviders]. */
    val provider: String,
    /** The number as it was sent to the register; null only after the company was erased. */
    val number: String?,
    /** When the register was asked. */
    val checkedAt: Instant,
    /** See [CheckResults]. */
    val result: String,
    /** The name the register returned. */
    val registerName: String?,
    /** The address the register returned. */
    val registerAddress: String?,
    /** A short reason for [CheckResults.UNAVAILABLE]: never a stack trace or a body. */
    val error: String?,
    /** When the row was written. */
    val createdAt: Instant,
) {
    /** The row without what identifies a person (R5): a number of a sole trader does. */
    public fun erased(): PartyCheck = copy(number = null, registerName = null, registerAddress = null, error = null)
}
