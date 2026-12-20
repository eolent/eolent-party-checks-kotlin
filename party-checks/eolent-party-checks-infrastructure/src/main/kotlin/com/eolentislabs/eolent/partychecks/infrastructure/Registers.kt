package com.eolentislabs.eolent.partychecks.infrastructure

import com.eolentislabs.eolent.partychecks.application.PartyCheckProvider
import com.eolentislabs.eolent.partychecks.application.RegisterAnswer
import com.eolentislabs.eolent.partychecks.domain.CheckProviders
import com.eolentislabs.eolent.partychecks.domain.CheckResults
import org.slf4j.LoggerFactory
import org.springframework.web.client.RestClient
import tools.jackson.core.JacksonException
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.net.URLEncoder

private const val HTTP_OK = 200
private const val HTTP_BAD_REQUEST = 400
private const val HTTP_NOT_FOUND = 404
private const val HTTP_TOO_MANY = 429

// An answer of a register is a few hundred bytes; a much larger one is not one of theirs.
private const val MAX_BODY = 1_000_000

private val LINE_BREAKS = Regex("""\s*[\r\n]+\s*""")
private val CODE = Regex("^[A-Z_]{1,60}$")
private val ANSWERED = Regex("""answered (\d{3})""")

/** What a register answered, before it is read: the status and the body. */
internal class Reply(
    val status: Int,
    val body: String,
)

private fun encode(part: String): String = URLEncoder.encode(part, Charsets.UTF_8)

/**
 * What the two registers share: one GET, and every way of not answering turned into `unavailable` (PRD N1, N3). The
 * client never throws for what the register or the network does.
 */
public abstract class RegisterClient(
    private val client: RestClient,
) : PartyCheckProvider {
    private val log = LoggerFactory.getLogger(javaClass)

    /** The path of the question, relative to the base address (no leading slash). */
    internal abstract fun path(number: String): String

    /** The answer in a `200` body, or null when the body is not what the register documents. */
    internal abstract fun read(body: JsonNode): RegisterAnswer?

    /** What a status that is not a success means; by default the register could not answer. */
    internal open fun refused(status: Int): RegisterAnswer = unavailable(if (status == HTTP_TOO_MANY) "rate limited" else "http $status")

    override fun check(number: String): RegisterAnswer =
        try {
            val reply = get(path(number))
            if (reply.status != HTTP_OK) {
                refused(reply.status)
            } else {
                val body = MAPPER.readTree(reply.body)
                (if (body.isObject) read(body) else null) ?: unavailable("malformed answer")
            }
        } catch (_: JacksonException) {
            unavailable("malformed answer")
        } catch (
            @Suppress("TooGenericExceptionCaught") failure: RuntimeException,
        ) {
            // N1: whatever the call throws (a timeout, a connection error, an open circuit, a bad base address) is a result,
            // never a failure of the caller.
            log.warn("The register {} gave no answer: {}", name, failure.javaClass.simpleName)
            unavailable(reasonOf(failure))
        }

    // The kernel's client says in the message of its 503 what happened to the call ("<client> answered 500.", "failed
    // (SocketTimeoutException)."): never a body, so a short reason is all that is kept.
    private fun reasonOf(failure: Throwable): String {
        val text =
            generateSequence(failure) { it.cause }.take(MAX_CAUSES).joinToString(" ") {
                it.javaClass.simpleName + " " +
                    it.message.orEmpty()
            }
        return when {
            "Timeout" in text || "timed out" in text -> "timeout"
            else -> ANSWERED.find(text)?.let { "http ${it.groupValues[1]}" } ?: "no answer"
        }
    }

    private fun get(path: String): Reply =
        checkNotNull(
            client
                .get()
                .uri(path)
                .exchange { _, response ->
                    val bytes = response.body.readNBytes(MAX_BODY + 1)
                    check(bytes.size <= MAX_BODY) { "The answer is larger than $MAX_BODY bytes." }
                    Reply(response.statusCode.value(), bytes.toString(Charsets.UTF_8))
                },
        )

    internal companion object {
        const val MAX_CAUSES = 5

        val MAPPER: JsonMapper = JsonMapper.builder().build()

        fun unavailable(reason: String) = RegisterAnswer(CheckResults.UNAVAILABLE, error = reason)

        /**
         * A text property of the body, trimmed, with its line breaks made spaces; null when missing, empty or the `---` that
         * VIES gives for what it does not disclose.
         */
        fun text(
            body: JsonNode,
            property: String,
        ): String? =
            body
                .get(property)
                ?.takeIf { it.isString }
                ?.stringValue()
                ?.let {
                    LINE_BREAKS
                        .replace(it, ", ")
                        .trim()
                        .trim(',')
                        .trim()
                }?.takeIf { it.isNotEmpty() && it != "---" }

        fun isCode(value: String) = CODE.matches(value)
    }
}

/** The EU VAT number check, `GET ms/{country}/vat/{number}` under the base address. */
public class ViesRegister(
    client: RestClient,
) : RegisterClient(client) {
    override val name: String = CheckProviders.VIES

    // The first two characters are the member state, the rest the number: the domain made sure of both.
    override fun path(number: String): String = "ms/${encode(number.take(2))}/vat/${encode(number.drop(2))}"

    override fun read(body: JsonNode): RegisterAnswer? {
        val isValid = body.get("isValid")?.takeIf { it.isBoolean } ?: return null
        if (isValid.booleanValue()) return RegisterAnswer(CheckResults.VALID, text(body, "name"), text(body, "address"))
        // Only an answer that rejects the number, or the input itself, is "invalid"; every other userError (MS_UNAVAILABLE, a
        // limit, a timeout) may be different a moment later.
        val error = text(body, "userError")
        return if (error == "INVALID" || error == "INVALID_INPUT") {
            RegisterAnswer(CheckResults.INVALID)
        } else {
            unavailable(error?.takeIf { isCode(it) && it != "VALID" } ?: "malformed answer")
        }
    }
}

/** The Czech business register, `GET ekonomicke-subjekty/{ico}` under the base address. */
public class AresRegister(
    client: RestClient,
) : RegisterClient(client) {
    override val name: String = CheckProviders.ARES

    override fun path(number: String): String = "ekonomicke-subjekty/" + encode(number)

    // An unknown number is 404 and a number ARES rejects is 400: both are what the register answers (N3).
    override fun refused(status: Int): RegisterAnswer =
        if (status == HTTP_NOT_FOUND || status == HTTP_BAD_REQUEST) RegisterAnswer(CheckResults.INVALID) else super.refused(status)

    override fun read(body: JsonNode): RegisterAnswer? {
        if (text(body, "ico") == null) return null
        val name = text(body, "obchodniJmeno") ?: return null
        val seat = body.get("sidlo")?.takeIf { it.isObject }
        return RegisterAnswer(CheckResults.VALID, name, seat?.let { text(it, "textovaAdresa") })
    }
}
