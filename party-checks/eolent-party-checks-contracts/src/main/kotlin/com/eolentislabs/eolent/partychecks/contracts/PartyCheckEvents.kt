package com.eolentislabs.eolent.partychecks.contracts

import java.util.UUID

/** The events of the Party checks module (PRD section 7). */
public object PartyCheckEvents {
    /** A number that a register said was valid is now said to be invalid (R4). */
    public const val INVALIDATED: String = "party-checks.check.invalidated"
}

/**
 * The data of [PartyCheckEvents.INVALIDATED]. It holds no name and no address: a company of kind `naturalPerson` is a
 * person's name. The tenant is the envelope's.
 */
public data class PartyCheckInvalidatedData(
    /** The check that found the number invalid. */
    val checkId: UUID,
    /** The company in the Parties module. */
    val companyId: UUID,
    /** The register: `vies` or `ares`. */
    val provider: String,
)
