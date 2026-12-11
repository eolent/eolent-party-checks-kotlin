package com.eolentislabs.eolent.partychecks.infrastructure

import com.eolentislabs.eolent.partychecks.application.CheckFilter
import com.eolentislabs.eolent.partychecks.application.CheckPosition
import com.eolentislabs.eolent.partychecks.application.CheckSubject
import com.eolentislabs.eolent.partychecks.application.PartyCheckStore
import com.eolentislabs.eolent.partychecks.domain.CheckResults
import com.eolentislabs.eolent.partychecks.domain.PartyCheck
import jakarta.persistence.EntityManager
import java.time.Instant
import java.util.UUID

private fun PartyCheckRow.toCheck() =
    PartyCheck(id, companyId, provider, number, checkedAt, result, registerName, registerAddress, error, createdAt)

private fun PartyCheckRow.copyFrom(check: PartyCheck) {
    id = check.id
    companyId = check.companyId
    provider = check.provider
    number = check.number
    checkedAt = check.checkedAt
    result = check.result
    registerName = check.registerName
    registerAddress = check.registerAddress
    error = check.error
    createdAt = check.createdAt
}

// The newest row of each company and register, never an older one that happens to have the wanted result (ERD section 3).
private const val NEWEST =
    "not exists (select 1 from PartyCheckRow n where n.companyId = r.companyId and n.provider = r.provider " +
        "and (n.checkedAt > r.checkedAt or (n.checkedAt = r.checkedAt and n.id > r.id)))"

/** The checks in the application's persistence context: the tenant filter of the data layer decides what exists. */
public class JpaPartyCheckStore(
    private val em: EntityManager,
) : PartyCheckStore {
    private fun rows(
        jpql: String,
        vararg parameters: Pair<String, Any?>,
        limit: Int? = null,
    ): List<PartyCheckRow> {
        val query = em.createQuery(jpql, PartyCheckRow::class.java)
        parameters.forEach { (name, value) -> query.setParameter(name, value) }
        limit?.let { query.setMaxResults(it) }
        return query.resultList
    }

    override fun add(check: PartyCheck) {
        em.persist(PartyCheckRow().also { it.copyFrom(check) })
    }

    override fun replace(check: PartyCheck) {
        em.find(PartyCheckRow::class.java, check.id)?.copyFrom(check)
    }

    override fun newest(
        companyId: UUID,
        provider: String,
    ): PartyCheck? =
        rows(
            "select r from PartyCheckRow r where r.companyId = :company and r.provider = :provider order by r.checkedAt desc, r.id desc",
            "company" to companyId,
            "provider" to provider,
            limit = 1,
        ).firstOrNull()?.toCheck()

    override fun newestAnswered(
        companyId: UUID,
        provider: String,
        number: String,
    ): PartyCheck? =
        rows(
            "select r from PartyCheckRow r where r.companyId = :company and r.provider = :provider and r.number = :number " +
                "and r.result <> :unavailable order by r.checkedAt desc, r.id desc",
            "company" to companyId,
            "provider" to provider,
            "number" to number,
            "unavailable" to CheckResults.UNAVAILABLE,
            limit = 1,
        ).firstOrNull()?.toCheck()

    override fun ofCompany(companyId: UUID): List<PartyCheck> =
        rows("select r from PartyCheckRow r where r.companyId = :company", "company" to companyId).map { it.toCheck() }

    override fun list(
        filter: CheckFilter,
        after: CheckPosition?,
        limit: Int,
    ): List<PartyCheck> {
        val (conditions, parameters) = conditions(filter)
        val all = conditions.toMutableList()
        val values = parameters.toMutableList()
        if (after != null) {
            all += "(r.checkedAt < :afterAt or (r.checkedAt = :afterAt and r.id < :afterId))"
            values += "afterAt" to after.checkedAt
            values += "afterId" to after.id
        }
        val where = if (all.isEmpty()) "" else " where " + all.joinToString(" and ")
        return rows(
            "select r from PartyCheckRow r$where order by r.checkedAt desc, r.id desc",
            *values.toTypedArray(),
            limit = limit + 1,
        ).map { it.toCheck() }
    }

    override fun count(filter: CheckFilter): Long {
        val (conditions, parameters) = conditions(filter)
        val where = if (conditions.isEmpty()) "" else " where " + conditions.joinToString(" and ")
        val query = em.createQuery("select count(r) from PartyCheckRow r$where", Long::class.javaObjectType)
        parameters.forEach { (name, value) -> query.setParameter(name, value) }
        return query.singleResult
    }

    override fun unavailable(
        before: Instant,
        after: CheckPosition?,
        limit: Int,
    ): List<CheckSubject> =
        subjects(
            "r.result = :unavailable and r.checkedAt < :before",
            after,
            limit,
            "unavailable" to CheckResults.UNAVAILABLE,
            "before" to before,
        )

    override fun answeredBefore(
        before: Instant,
        after: CheckPosition?,
        limit: Int,
    ): List<CheckSubject> =
        subjects(
            "r.result <> :unavailable and r.checkedAt < :before",
            after,
            limit,
            "unavailable" to CheckResults.UNAVAILABLE,
            "before" to before,
        )

    // The newest check of each company and register that matches [condition], oldest first, after the position [after].
    private fun subjects(
        condition: String,
        after: CheckPosition?,
        limit: Int,
        vararg parameters: Pair<String, Any?>,
    ): List<CheckSubject> {
        val values = parameters.toMutableList()
        var where = "$condition and $NEWEST"
        if (after != null) {
            where += " and (r.checkedAt > :afterAt or (r.checkedAt = :afterAt and r.id > :afterId))"
            values += "afterAt" to after.checkedAt
            values += "afterId" to after.id
        }
        return rows("select r from PartyCheckRow r where $where order by r.checkedAt asc, r.id asc", *values.toTypedArray(), limit = limit)
            .map { CheckSubject(it.companyId, it.provider, CheckPosition(it.checkedAt, it.id)) }
    }

    private fun conditions(filter: CheckFilter): Pair<List<String>, List<Pair<String, Any?>>> {
        val conditions = mutableListOf<String>()
        val parameters = mutableListOf<Pair<String, Any?>>()
        if (filter.results.isNotEmpty()) {
            conditions += "r.result in :results"
            parameters += "results" to filter.results
        }
        if (filter.companyIds.isNotEmpty()) {
            conditions += "r.companyId in :companies"
            parameters += "companies" to filter.companyIds
        }
        if (filter.providers.isNotEmpty()) {
            conditions += "r.provider in :providers"
            parameters += "providers" to filter.providers
        }
        return conditions to parameters
    }
}
