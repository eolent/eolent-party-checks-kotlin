package com.eolentislabs.eolent.partychecks.domain

/** Which register applies to a company, and the number as it is sent (PRD W2). */
public object RegisterNumbers {
    // The member states as VIES writes them: Greece is EL, not the ISO code GR.
    private val viesCountries =
        setOf(
            "AT",
            "BE",
            "BG",
            "CY",
            "CZ",
            "DE",
            "DK",
            "EE",
            "EL",
            "ES",
            "FI",
            "FR",
            "HR",
            "HU",
            "IE",
            "IT",
            "LT",
            "LU",
            "LV",
            "MT",
            "NL",
            "PL",
            "PT",
            "RO",
            "SE",
            "SI",
            "SK",
        )

    private const val MAX_NUMBER_LENGTH = 48
    private const val PREFIX_LENGTH = 2
    private const val ICO_LENGTH = 8

    /**
     * The VAT identification number VIES is asked about (the two letters of the member state and the number), or null
     * when VIES does not apply. The country comes from the number's prefix and, without one, from [country]. A number
     * with the prefix of a country that is no member state is not asked about.
     */
    public fun vies(
        taxNumber: String?,
        country: String?,
    ): String? {
        val number = clean(taxNumber) ?: return null
        val prefix =
            if (number.length > PREFIX_LENGTH &&
                number.take(PREFIX_LENGTH).all(::isAsciiLetter)
            ) {
                number.take(PREFIX_LENGTH)
            } else {
                null
            }
        viesCountry(prefix)?.let { return sendable(it, number.drop(PREFIX_LENGTH)) }
        // The key of a French VAT number may be two letters, so such a number without its prefix is still French; elsewhere
        // two leading letters name another country.
        return if (prefix == null || country == "FR") viesCountry(country)?.let { sendable(it, number) } else null
    }

    /** The Czech registration number (IČO) ARES is asked about, eight digits, or null when ARES does not apply. */
    public fun ares(
        registrationNumber: String?,
        country: String?,
    ): String? {
        val number = if (country == "CZ") clean(registrationNumber) else null
        return number?.takeIf { it.length <= ICO_LENGTH && it.all(::isAsciiDigit) }?.padStart(ICO_LENGTH, '0')
    }

    private fun viesCountry(code: String?): String? = (if (code == "GR") "EL" else code)?.takeIf { it in viesCountries }

    // The number goes into the path of the request: only ASCII letters and digits, and short enough for the column (ERD).
    private fun clean(value: String?): String? =
        value
            ?.takeIf {
                it.isNotEmpty() && it.length <= MAX_NUMBER_LENGTH &&
                    it.all { c ->
                        isAsciiLetter(c) || isAsciiDigit(c)
                    }
            }?.uppercase()

    private fun sendable(
        country: String,
        number: String,
    ): String? = if (number.isEmpty()) null else country + number

    private fun isAsciiLetter(c: Char) = c in 'a'..'z' || c in 'A'..'Z'

    private fun isAsciiDigit(c: Char) = c in '0'..'9'
}
