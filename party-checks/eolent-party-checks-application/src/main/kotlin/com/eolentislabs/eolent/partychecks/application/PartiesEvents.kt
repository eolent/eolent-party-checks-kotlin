package com.eolentislabs.eolent.partychecks.application

import com.eolentislabs.eolent.kernel.events.EventEnvelope
import com.eolentislabs.eolent.kernel.outbox.EventSubscriber
import java.util.UUID

/**
 * The events of Parties the module listens to (PRD section 7), with the one property of their data it reads (the company's
 * id). They are text, as in the Parties manifest: the module depends on no code of Parties for them.
 */
public object PartiesEvents {
    /** A company was created. */
    public const val COMPANY_CREATED: String = "parties.company.created"

    /** A company was changed. */
    public const val COMPANY_UPDATED: String = "parties.company.updated"

    /** A company was erased. */
    public const val COMPANY_ERASED: String = "parties.company.erased"

    internal fun companyOf(envelope: EventEnvelope): UUID = named(envelope, "companyId")

    // The erased event of Parties names the record "id", the other company events "companyId".
    internal fun erasedOf(envelope: EventEnvelope): UUID = named(envelope, "id")

    private fun named(
        envelope: EventEnvelope,
        property: String,
    ): UUID {
        val text =
            envelope.data
                .get(property)
                ?.takeIf { it.isString }
                ?.stringValue()
        val id = text?.let { runCatching { UUID.fromString(it) }.getOrNull() }
        return checkNotNull(id?.takeIf { it != UUID(0, 0) }) { "The ${envelope.type} event names no company." }
    }
}

/**
 * Checks the numbers of a company that was created or changed (W1). The outbox is the queue: the event is delivered after
 * the company is saved, outside its request (N2), and a delivery that is repeated finds the check already made.
 */
public class CompanyChangedSubscriber(
    private val service: PartyCheckService,
) : EventSubscriber {
    override val eventTypes: Set<String> = setOf(PartiesEvents.COMPANY_CREATED, PartiesEvents.COMPANY_UPDATED)

    override fun handle(envelope: EventEnvelope) {
        service.checkChanged(PartiesEvents.companyOf(envelope))
    }
}

/** Removes what identifies the company from its checks when the company is erased (R5). */
public class CompanyErasedSubscriber(
    private val service: PartyCheckService,
) : EventSubscriber {
    override val eventTypes: Set<String> = setOf(PartiesEvents.COMPANY_ERASED)

    override fun handle(envelope: EventEnvelope) {
        service.erase(PartiesEvents.erasedOf(envelope))
    }
}
