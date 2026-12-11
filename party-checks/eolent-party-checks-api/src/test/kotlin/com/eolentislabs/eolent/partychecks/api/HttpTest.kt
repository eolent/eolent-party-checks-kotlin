package com.eolentislabs.eolent.partychecks.api

import org.junit.jupiter.api.BeforeEach
import java.net.URLEncoder
import java.time.Duration
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * What the operations do over HTTP: *Check now*, what the company screen reads, the list with its filter, permissions and the
 * tenant boundary.
 */
class HttpTest : PartyChecksTestBase() {
    @BeforeEach
    fun registers() {
        vies("invalid.json")
        ares("valid.json")
    }

    private fun get(
        url: String,
        caller: PrincipalCaller = admin,
    ): Answer = caller.get(url).also { assertEquals(200, it.status, "$url ${it.body}") }

    private fun texts(
        answer: Answer,
        property: String,
    ): List<String> = answer.items.map { it[property] as String }

    private fun String.encoded() = URLEncoder.encode(this, Charsets.UTF_8)

    @Test
    @Trait("requirement", "W3")
    @Trait("requirement", "R2")
    fun `a person checks a company now and sees the newest result of each register`() {
        val ico = number()
        val (id, _) = company(ico, "CZ$ico", name = "Example Trading")
        val url = "/api/v1/companies/$id/party-checks"
        val empty = get(url)
        assertTrue(empty.items.isEmpty())
        assertEquals(listOf("ares", "vies"), empty.body["providers"])

        assertEquals(200, admin.post(url).status)
        advance(Duration.ofMinutes(1))
        val second = admin.post(url)
        assertEquals(200, second.status, second.body.toString())

        val shown = get(url)
        assertEquals(listOf("ares", "vies"), texts(shown, "provider"))
        assertEquals(listOf("valid", "invalid"), texts(shown, "result"))
        val ares = shown.items[0]
        assertEquals("Example Trading", ares["companyName"])
        assertEquals("Example Trading s.r.o.", ares["registerName"])
        assertEquals("Vzorova 1, 602 00 Brno", ares["registerAddress"])
        assertTrue(Instant.parse(ares["checkedAt"] as String).isAfter(Instant.EPOCH))
        // Only the newest of each register is shown, however often it was asked.
        assertEquals(2, shown.items.size)
        assertEquals(4, rows().size)
    }

    @Test
    @Trait("requirement", "R3")
    fun `the checks of the tenant are listed newest first with a filter on the result in pages`() {
        val ico = number()
        company(ico, "CZ$ico")
        deliver()
        advance(Duration.ofMinutes(1))
        val (second, _) = company(number(), name = "Second")
        deliver()

        val all = get("/api/v1/party-checks?includeTotal=true")
        assertEquals(3, all.body["totalCount"])
        assertEquals("Second", texts(all, "companyName")[0])
        assertEquals(listOf("invalid"), texts(get("/api/v1/party-checks?filter[result]=invalid"), "result"))
        assertEquals(listOf("ares", "ares"), texts(get("/api/v1/party-checks?filter[provider]=ares"), "provider"))
        assertEquals(listOf(second), texts(get("/api/v1/party-checks?filter[companyId]=$second"), "companyId"))

        val page = get("/api/v1/party-checks?limit=2")
        val cursor = (page.body["nextCursor"] as String).encoded()
        val rest = get("/api/v1/party-checks?limit=2&cursor=$cursor")
        assertNull(rest.body["nextCursor"])
        assertEquals(3, (texts(page, "id") + texts(rest, "id")).distinct().size)

        listOf("filter[result]=maybe", "filter[provider]=other", "sort=checkedAt", "cursor=nonsense").forEach {
            assertEquals(400, admin.get("/api/v1/party-checks?$it").status, it)
        }
    }

    @Test
    @Trait("requirement", "W3")
    fun `check now needs its permission and another tenant sees nothing`() {
        val (id, _) = company(number())
        deliver()
        assertEquals(403, reader.post("/api/v1/companies/$id/party-checks").status)
        assertEquals(403, reader.get("/api/v1/party-checks").status)
        assertEquals(401, PrincipalCaller(restClient, null).get("/api/v1/party-checks").status)

        assertEquals(404, adminB.get("/api/v1/companies/$id/party-checks").status)
        assertTrue(get("/api/v1/party-checks", adminB).items.isEmpty())
        assertEquals(404, admin.post("/api/v1/companies/0192f000-0000-7000-8000-0000000000ff/party-checks").status)
        assertEquals(404, admin.get("/api/v1/companies/nonsense/party-checks").status)
    }
}
