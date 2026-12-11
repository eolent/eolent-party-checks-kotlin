package com.eolentislabs.eolent.partychecks.api

import com.eolentislabs.eolent.kernel.errors.NotFoundException
import com.eolentislabs.eolent.kernel.errors.PlatformErrors
import com.eolentislabs.eolent.kernel.errors.ProblemLocation
import com.eolentislabs.eolent.kernel.errors.ValidationException
import com.eolentislabs.eolent.parties.contracts.CompanyLookup
import com.eolentislabs.eolent.partychecks.application.CheckFilter
import com.eolentislabs.eolent.partychecks.application.CheckPosition
import com.eolentislabs.eolent.partychecks.application.PartyCheckService
import com.eolentislabs.eolent.partychecks.application.PartyCheckStore
import com.eolentislabs.eolent.partychecks.domain.CheckProviders
import com.eolentislabs.eolent.partychecks.domain.CheckResults
import com.eolentislabs.eolent.partychecks.domain.PartyCheck
import com.eolentislabs.eolent.web.api.EolentList
import com.eolentislabs.eolent.web.api.ListCursors
import com.eolentislabs.eolent.web.api.ListFilter
import com.eolentislabs.eolent.web.api.ListFilterType
import com.eolentislabs.eolent.web.api.ListPage
import com.eolentislabs.eolent.web.api.ListRequest
import com.eolentislabs.eolent.web.api.page
import com.eolentislabs.eolent.web.security.EolentOperation
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RestController
import java.time.Instant
import java.util.UUID

/** A check as the API shows it (PRD R1). `companyName` is read from Parties and is null when Parties has no such company. */
public data class PartyCheckResponse(
    val id: UUID,
    val companyId: UUID,
    val companyName: String?,
    val provider: String,
    val number: String?,
    val checkedAt: Instant,
    val result: String,
    val registerName: String?,
    val registerAddress: String?,
    val error: String?,
    val createdAt: Instant,
)

/** The checks of one company (R2): the newest per register, and the registers *Check now* would ask. */
public data class CompanyChecksResponse(
    val items: List<PartyCheckResponse>,
    val providers: List<String>,
)

private fun invalidParameter(name: String) = ValidationException.of(PlatformErrors.Items.INVALID, ProblemLocation.Parameter(name))

// An id that is not a UUID names nothing, like an id of another tenant: the same 404.
private fun id(text: String): UUID =
    runCatching { UUID.fromString(text) }.getOrNull()?.takeIf { it.toString() == text.lowercase() } ?: throw NotFoundException()

/** The operations of the manifest (`partyChecks*`). */
@RestController
public class PartyChecksController(
    private val checks: PartyCheckService,
    private val store: PartyCheckStore,
    private val companies: CompanyLookup,
    private val cursors: ListCursors,
) {
    @GetMapping("/api/v1/party-checks")
    @EolentOperation("partyChecksList")
    @EolentList(
        filters = [ListFilter("result"), ListFilter("provider"), ListFilter("companyId", ListFilterType.UUID)],
        sortable = ["checkedAt"],
        defaultSort = "-checkedAt",
    )
    public fun list(request: ListRequest): ListPage<PartyCheckResponse> {
        val sort = request.sort.singleOrNull()
        if (sort == null || !sort.descending) throw invalidParameter("sort")
        val filter =
            CheckFilter(
                values(request, "result", CheckResults.ALL),
                request.equal["companyId"]?.map { it as UUID }.orEmpty(),
                values(request, "provider", CheckProviders.ALL),
            )
        val after = position(request)
        val total = if (request.includeTotal) store.count(filter) else null
        val found = store.list(filter, after, request.limit)
        val page = found.take(request.limit)
        return cursors.page(
            show(page),
            request,
            found.size > page.size,
            { listOf(it.checkedAt.toString(), it.id.toString()) },
            total,
        )
    }

    @GetMapping("/api/v1/companies/{companyId}/party-checks")
    @EolentOperation("partyChecksCompaniesGet")
    public fun ofCompany(
        @PathVariable companyId: String,
    ): CompanyChecksResponse = shown(checks.ofCompany(id(companyId)))

    @PostMapping("/api/v1/companies/{companyId}/party-checks")
    @EolentOperation("partyChecksCompaniesCheck", idempotent = true)
    public fun checkNow(
        @PathVariable companyId: String,
    ): CompanyChecksResponse = shown(checks.checkNow(id(companyId)))

    private fun shown(result: com.eolentislabs.eolent.partychecks.application.CompanyChecks) =
        CompanyChecksResponse(show(result.latest), result.providers)

    private fun values(
        request: ListRequest,
        property: String,
        allowed: Set<String>,
    ): List<String> {
        val values = request.equal[property]?.map { it.toString() }.orEmpty()
        return if (allowed.containsAll(values)) values else throw invalidParameter("filter[$property]")
    }

    private fun position(request: ListRequest): CheckPosition? {
        val values = request.after.takeIf { it.isNotEmpty() } ?: return null
        val parsed =
            values.takeIf { it.size == 2 }?.let { (checkedAt, id) ->
                runCatching { CheckPosition(Instant.parse(checkedAt), UUID.fromString(id)) }.getOrNull()
            }
        return parsed ?: throw invalidParameter("cursor")
    }

    // The names come from Parties through its lookup, at most a page of ids at once (ADR 0009: no join across modules).
    private fun show(rows: List<PartyCheck>): List<PartyCheckResponse> {
        val ids = rows.map { it.companyId }.distinct()
        val names =
            ids.chunked(CompanyLookup.MAX_ITEMS).flatMap { companies.getMany(it) }.associate { it.id to it.name }
        return rows.map {
            PartyCheckResponse(
                it.id,
                it.companyId,
                names[it.companyId],
                it.provider,
                it.number,
                it.checkedAt,
                it.result,
                it.registerName,
                it.registerAddress,
                it.error,
                it.createdAt,
            )
        }
    }
}
