package com.eolentislabs.eolent.partychecks.api

import com.eolentislabs.eolent.kernel.manifest.ManifestValue
import tools.jackson.databind.json.JsonMapper
import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** When a check runs and what is stored, from the events of Parties and from the jobs. */
class CheckingTest : PartyChecksTestBase() {
    private val mapper = JsonMapper.builder().build()

    private fun ares(
        status: Int,
        body: String,
    ) {
        FakeRegisters.ares = { Reply(body, status) }
    }

    private fun deactivate(
        id: String,
        etag: String?,
    ): String? = admin.call("POST", "/api/v1/companies/$id/deactivate", etag = etag).etag

    private fun String.taxNumber() = "CZ$this"

    @Test
    @Trait("requirement", "W1")
    @Trait("requirement", "N2")
    fun `a company is saved while the registers fail and the check is queued`() {
        val ico = number()
        val (id, etag) = company(ico, ico.taxNumber())

        // Saved, and nothing asked yet: the check waits in the outbox.
        assertTrue(FakeRegisters.requests.isEmpty())
        deliver()
        val rows = rows()
        assertEquals(listOf("ares", "vies"), rows.map { it["provider"] }.sortedBy { it as String })
        assertTrue(rows.all { it["result"] == "unavailable" }, rows.toString())

        change(id, etag, mapOf("name" to "Renamed"))
        deliver()
        assertEquals(2, rows().size)
    }

    @Test
    @Trait("requirement", "W1")
    fun `only a changed number is checked again`() {
        vies("valid.json")
        ares("valid.json")
        val ico = number()
        val (id, etag) = company(ico, ico.taxNumber())
        deliver()

        val renamed = change(id, etag, mapOf("name" to "Renamed"))
        deliver()
        assertEquals(2, FakeRegisters.requests.size)

        val other = number()
        change(id, renamed, mapOf("taxNumber" to other.taxNumber()))
        deliver()
        assertEquals(1 to 2, calls("ares") to calls("vies"))
        assertEquals(other.taxNumber(), rows().last()["number"])
    }

    @Test
    @Trait("requirement", "W1")
    fun `a company with no number is not checked`() {
        company()
        deliver()
        assertTrue(FakeRegisters.requests.isEmpty())
        assertTrue(rows().isEmpty())
    }

    @Test
    @Trait("requirement", "S1")
    fun `with no register named nothing is asked or queued by events the person or the jobs`() {
        providers("")
        val ico = number()
        val (id, _) = company(ico, ico.taxNumber())
        deliver()
        val response = admin.post("/api/v1/companies/$id/party-checks")
        assertEquals(200, response.status)
        assertEquals(emptyList<Any>(), response.body["providers"])
        run("PartyChecks.Retry")
        assertTrue(FakeRegisters.requests.isEmpty())
        assertTrue(rows().isEmpty())

        // Switched off after a failed check: the retry job is silent too.
        providers("vies,ares")
        company(number())
        deliver()
        val asked = FakeRegisters.requests.size
        providers("")
        run("PartyChecks.Retry")
        assertEquals(asked, FakeRegisters.requests.size)
    }

    @Test
    @Trait("requirement", "S1")
    fun `only the registers the tenant names are asked`() {
        providers(" ARES ")
        ares("valid.json")
        val ico = number()
        company(ico, ico.taxNumber())
        deliver()
        assertEquals(1 to 0, calls("ares") to calls("vies"))
    }

    @Test
    @Trait("requirement", "S3")
    fun `the address of a register is a setting of the deployment`() {
        vies("valid.json")
        ares("valid.json")
        val ico = number()
        company(ico, ico.taxNumber())
        deliver()
        assertTrue("/ares/ekonomicke-subjekty/$ico" in FakeRegisters.requests, FakeRegisters.requests.toString())
        assertTrue("/vies/ms/CZ/vat/$ico" in FakeRegisters.requests, FakeRegisters.requests.toString())

        settings.set(
            "PartyChecks.Ares.BaseAddress",
            com.eolentislabs.eolent.kernel.settings.SettingLevel.GLOBAL,
            ManifestValue.Text(FakeRegisters.url("ares/v2/")),
        )
        val second = number()
        company(second)
        deliver()
        assertTrue("/ares/v2/ekonomicke-subjekty/$second" in FakeRegisters.requests, FakeRegisters.requests.toString())
    }

    @Test
    @Trait("requirement", "R1")
    fun `each answer of VIES is stored`() {
        listOf(
            Triple("valid.json", "valid", "Example Trading s.r.o." to "Vzorova 1, 602 00 Brno"),
            Triple("valid-undisclosed.json", "valid", null to null),
            Triple("invalid.json", "invalid", null to null),
        ).forEach { (file, result, shown) ->
            jdbc.update("delete from partychecks_check")
            vies(file)
            val vat = number().taxNumber()
            val (id, _) = company(taxNumber = vat)
            deliver()
            val row = rows().single()
            assertEquals(
                listOf<Any?>(id, "vies", vat, result, shown.first, shown.second, null),
                listOf(
                    row["company_id"].toString(),
                    row["provider"],
                    row["number"],
                    row["result"],
                    row["register_name"],
                    row["register_address"],
                    row["error"],
                ),
                file,
            )
        }
    }

    @Test
    @Trait("requirement", "R1")
    @Trait("requirement", "N3")
    fun `each answer of ARES is stored`() {
        listOf(
            Triple("valid.json" to 200, "valid", "Example Trading s.r.o." to "Vzorova 1, 602 00 Brno"),
            Triple("not-found.json" to 404, "invalid", null to null),
        ).forEach { (answer, result, shown) ->
            jdbc.update("delete from partychecks_check")
            FakeRegisters.requests.clear()
            ares(answer.second, recorded("ares/${answer.first}"))
            val ico = number()
            company(ico)
            deliver()
            val row = rows().single()
            assertEquals(
                listOf<Any?>("ares", ico, result, shown.first, shown.second),
                listOf(row["provider"], row["number"], row["result"], row["register_name"], row["register_address"]),
            )

            // An unknown number is an answer: the retry job does not ask again.
            run("PartyChecks.Retry")
            assertEquals(1, FakeRegisters.requests.size)
        }
    }

    @Test
    @Trait("requirement", "N3")
    fun `a rejected input is invalid and a register that cannot answer is unavailable`() {
        listOf(
            Triple("invalid-input.json", "invalid", null),
            Triple("ms-unavailable.json", "unavailable", "MS_UNAVAILABLE"),
        ).forEach { (file, result, error) ->
            jdbc.update("delete from partychecks_check")
            vies(file)
            company(taxNumber = number().taxNumber())
            deliver()
            val row = rows().single()
            assertEquals(result to error, row["result"] to row["error"], file)
        }
    }

    @Test
    @Trait("requirement", "N1")
    @Trait("requirement", "N3")
    fun `an outage a limit or a malformed answer is unavailable`() {
        listOf(
            Triple(500 to "{}", "http 500", 3), // Two retries of the call (the outgoing call convention).
            Triple(429 to "{}", "rate limited", 1),
            Triple(200 to "<html>maintenance</html>", "malformed answer", 1),
            Triple(200 to "{}", "malformed answer", 1),
            Triple(200 to "[]", "malformed answer", 1),
        ).forEach { (answer, error, calls) ->
            jdbc.update("delete from partychecks_check")
            FakeRegisters.requests.clear()
            FakeRegisters.vies = { Reply(answer.second, answer.first) }
            FakeRegisters.ares = { Reply(answer.second, answer.first) }
            val ico = number()
            company(ico, ico.taxNumber())
            deliver()
            val rows = rows()
            assertEquals(2, rows.size, "$answer $rows")
            assertEquals(calls to calls, calls("ares") to calls("vies"), "$answer ${FakeRegisters.requests}")
            assertTrue(rows.all { it["result"] == "unavailable" && it["error"] == error }, "$answer $rows")
        }
    }

    @Test
    @Trait("requirement", "N1")
    fun `a timeout is unavailable`() {
        FakeRegisters.vies = { Reply("{}", delayMillis = TIMEOUT_MILLIS) }
        company(taxNumber = number().taxNumber())
        deliver()
        val row = rows().single()
        assertEquals("unavailable" to "timeout", row["result"] to row["error"])
    }

    @Test
    @Trait("requirement", "W4")
    fun `the retry job asks again where the newest result is unavailable and skips a deactivated company`() {
        val (id, etag) = company(number())
        val (gone, goneTag) = company(number(), name = "Gone")
        deliver()

        // The company is editable during the outage, and the retry later stores the result.
        change(id, etag, mapOf("name" to "Edited during the outage"))
        deactivate(gone, goneTag)
        deliver()
        ares("valid.json")
        val before = FakeRegisters.requests.size

        advance(Duration.ofHours(1))
        run("PartyChecks.Retry")
        assertEquals(before + 1, FakeRegisters.requests.size)
        assertEquals("valid", rows().last { it["company_id"].toString() == id }["result"])

        // The older "unavailable" row of a company that has an answer is not retried.
        run("PartyChecks.Retry")
        assertEquals(before + 1, FakeRegisters.requests.size)
    }

    @Test
    @Trait("requirement", "W4")
    fun `a retry whose attempt is over stops before the next company and the next run goes on`() {
        company(number())
        company(number())
        deliver()
        ares("valid.json")
        advance(Duration.ofMinutes(1))
        val before = FakeRegisters.requests.size

        run("PartyChecks.Retry", attemptSeconds = -1)
        assertEquals(before, FakeRegisters.requests.size)

        run("PartyChecks.Retry")
        assertEquals(before + 2, FakeRegisters.requests.size)
    }

    @Test
    @Trait("requirement", "W4")
    fun `a company that is skipped does not hold up the ones behind it in a batch`() {
        // The oldest unavailable result belongs to a company that is deactivated: it never gets a new row.
        val (gone, goneTag) = company(number(), name = "Gone")
        deliver()
        advance(Duration.ofMinutes(1))
        val (second, _) = company(number(), name = "Second")
        deliver()
        advance(Duration.ofMinutes(1))
        val (third, _) = company(number(), name = "Third")
        deliver()
        deactivate(gone, goneTag)
        ares("valid.json")
        advance(Duration.ofHours(1))
        val before = FakeRegisters.requests.size

        withBatch(1) { it.retry() }
        assertEquals(before + 1, FakeRegisters.requests.size)
        assertEquals("valid", rows().last { it["company_id"].toString() == second }["result"])

        withBatch(1) { it.retry() }
        assertEquals(before + 2, FakeRegisters.requests.size)
        assertEquals("valid", rows().last { it["company_id"].toString() == third }["result"])

        // Nothing is left but the deactivated company, which is never asked.
        withBatch(1) { it.retry() }
        assertEquals(before + 2, FakeRegisters.requests.size)
    }

    @Test
    @Trait("requirement", "W5")
    @Trait("requirement", "S2")
    fun `old results are checked again only when switched on`() {
        ares("valid.json")
        company(number())
        deliver()

        advance(Duration.ofDays(31))
        run("PartyChecks.Recheck")
        assertEquals(1, FakeRegisters.requests.size)

        set("PartyChecks.Recheck.Enabled", ManifestValue.Bool(true))
        run("PartyChecks.Recheck")
        assertEquals(2, FakeRegisters.requests.size)

        // Now fresh; after the 30 days of the default it is old, with another number of days it is old sooner.
        advance(Duration.ofDays(8))
        run("PartyChecks.Recheck")
        assertEquals(2, FakeRegisters.requests.size)
        set("PartyChecks.Recheck.Days", ManifestValue.Integer(7))
        run("PartyChecks.Recheck")
        assertEquals(3, FakeRegisters.requests.size)
    }

    @Test
    @Trait("requirement", "R4")
    fun `a number that was valid and is now invalid publishes once`() {
        ares("valid.json")
        val (id, _) = company(number(), name = "A person trading")
        deliver()

        fun check() {
            advance(Duration.ofMinutes(1))
            assertEquals(200, admin.post("/api/v1/companies/$id/party-checks").status)
            deliver()
        }

        // Unavailable is not a change: it publishes nothing and is looked past.
        ares(503, "{}")
        check()
        assertTrue(published().isEmpty())

        ares(404, recorded("ares/not-found.json"))
        check()
        check()
        val event = published().single()
        val invalid = rows().first { it["result"] == "invalid" }
        val data = mapper.readTree(event).get("data")
        assertEquals(invalid["id"].toString(), data.get("checkId").asString())
        assertEquals(id, data.get("companyId").asString())
        assertEquals("ares", data.get("provider").asString())
        assertEquals(listOf("checkId", "companyId", "provider"), data.propertyNames().toList().sorted())
        assertEquals(Principals.TENANT.toString(), mapper.readTree(event).get("tenantid").asString())
    }

    @Test
    @Trait("requirement", "R4")
    fun `another number that is invalid is no change of the old one`() {
        ares("valid.json")
        val (id, etag) = company(number())
        deliver()
        ares(404, recorded("ares/not-found.json"))
        change(id, etag, mapOf("registrationNumber" to number()))
        deliver()
        assertEquals(listOf("valid", "invalid"), rows().map { it["result"] })
        assertTrue(published().isEmpty())
    }

    @Test
    @Trait("requirement", "R5")
    @Trait("requirement", "W4")
    @Trait("requirement", "W5")
    fun `a deactivated company is not checked by an event a person or a job`() {
        val (id, etag) = company(number())
        deliver()
        val deactivated = deactivate(id, etag)
        change(id, deactivated, mapOf("registrationNumber" to number()))
        deliver()
        val asked = FakeRegisters.requests.size

        val response = admin.post("/api/v1/companies/$id/party-checks")
        assertEquals(400, response.status)
        assertEquals(listOf("PartyChecks.Check.CompanyNotActive"), response.codes)
        set("PartyChecks.Recheck.Enabled", ManifestValue.Bool(true))
        advance(Duration.ofDays(31))
        run("PartyChecks.Retry")
        run("PartyChecks.Recheck")
        assertEquals(asked, FakeRegisters.requests.size)
    }

    @Test
    @Trait("requirement", "R5")
    fun `erasing a company removes its numbers names addresses and errors and ends its checks`() {
        vies("valid.json")
        val ico = number()
        val (id, etag) = company(ico, ico.taxNumber())
        deliver()
        val erased = admin.call("POST", "/api/v1/companies/$id/erase", etag = etag)
        assertEquals(200, erased.status, erased.body.toString())
        deliver()

        val rows = rows()
        assertEquals(2, rows.size)
        assertTrue(
            rows.all {
                listOf("number", "register_name", "register_address", "error").all { column ->
                    it[column] == null
                }
            },
            rows.toString(),
        )
        val asked = FakeRegisters.requests.size
        assertEquals(400, admin.post("/api/v1/companies/$id/party-checks").status)
        run("PartyChecks.Retry")
        assertEquals(asked, FakeRegisters.requests.size)
    }

    @Test
    @Trait("requirement", "R5")
    fun `an answer that arrives after the company was deactivated is not kept`() {
        val (id, etag) = company(number())
        FakeRegisters.ares = {
            deactivate(id, etag)
            Reply("""{"ico":"12345678","obchodniJmeno":"Example"}""")
        }
        deliver()
        assertEquals(1, FakeRegisters.requests.size)
        assertTrue(rows().isEmpty())
        assertNull(rows().firstOrNull())
    }

    private fun published(): List<String> =
        jdbc
            .queryForList(
                "select json from eolent_outbox where type = 'party-checks.check.invalidated'",
                String::class.java,
            ).filterNotNull()

    private companion object {
        const val TIMEOUT_MILLIS = 3500L
    }
}
