package com.eolentislabs.eolent.partychecks.api

import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The module reads the id of the company from the data of the Parties events: `companyId` of the created and updated ones, `id`
 * of the erased one (the Parties manifest names the events, not their data). The test reads them where Parties writes them, the
 * outbox, so a change of Parties that renames a property fails here and not in a tenant's data.
 */
class PartiesEventsTest : PartyChecksTestBase() {
    private val mapper = JsonMapper.builder().build()

    private fun data(type: String): JsonNode {
        val json =
            jdbc.queryForObject("select json from eolent_outbox where type = ? order by created_at desc limit 1", String::class.java, type)
        return mapper.readTree(json).get("data")
    }

    @Test
    fun `the events of Parties name the company as the module reads them`() {
        providers("")
        val (id, etag) = company(number())
        assertEquals(id, data("parties.company.created").get("companyId").asString())

        val renamed = change(id, etag, mapOf("name" to "Renamed"))
        assertEquals(id, data("parties.company.updated").get("companyId").asString())

        assertEquals(200, admin.call("POST", "/api/v1/companies/$id/erase", etag = renamed).status)
        assertEquals(id, data("parties.company.erased").get("id").asString())
    }
}
