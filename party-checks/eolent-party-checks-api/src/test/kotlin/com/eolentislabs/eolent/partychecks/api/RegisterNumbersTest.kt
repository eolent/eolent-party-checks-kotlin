package com.eolentislabs.eolent.partychecks.api

import com.eolentislabs.eolent.partychecks.domain.RegisterNumbers
import kotlin.test.Test
import kotlin.test.assertEquals

/** Which register applies to a country and number (PRD W2). */
class RegisterNumbersTest {
    @Test
    @Trait("requirement", "W2")
    fun `VIES applies to a number of a member state`() {
        val cases =
            listOf(
                Triple("CZ12345678", "CZ", "CZ12345678"),
                Triple("12345678", "CZ", "CZ12345678"),
                Triple("SK1234567890", "CZ", "SK1234567890"), // The prefix of the number wins over the country of the company.
                Triple("EL123456789", "GR", "EL123456789"),
                Triple("GR123456789", null, "EL123456789"), // VIES writes Greece as EL, not as the ISO code.
                Triple("123456789", "GR", "EL123456789"),
                Triple("ATU12345678", null, "ATU12345678"),
                Triple("U12345678", "AT", "ATU12345678"),
                Triple("AB123456789", "FR", "FRAB123456789"), // A French key of two letters is not a prefix.
                Triple("GB123456789", "CZ", null),
                Triple("123456789", "US", null),
                Triple("123456789", null, null),
                Triple("CZ12/345", "CZ", null),
                Triple(null, "CZ", null),
            )
        cases.forEach { (tax, country, sent) -> assertEquals(sent, RegisterNumbers.vies(tax, country), "$tax $country") }
    }

    @Test
    @Trait("requirement", "W2")
    fun `ARES applies to a Czech registration number`() {
        val cases =
            listOf(
                Triple("12345678", "CZ", "12345678"),
                Triple("25596", "CZ", "00025596"),
                Triple("123456789", "CZ", null),
                Triple("12A45678", "CZ", null),
                Triple("12345678", "SK", null),
                Triple(null, "CZ", null),
            )
        cases.forEach { (number, country, sent) -> assertEquals(sent, RegisterNumbers.ares(number, country), "$number $country") }
    }
}
