package com.phoneuse.agent

import com.phoneuse.risk.RiskCategory

/**
 * Switchable confirmations in Settings: [SEND] (messages, mail, posts) and [CHANGE] (settings, alarms, wallpaper).
 * Both default to ON. [MONEY], [SECURITY], and [DELETE] are strictly always-confirm and never bypass the popup.
 */
object ConfirmPolicy {
    val SWITCHABLE: Set<RiskCategory> = setOf(RiskCategory.SEND, RiskCategory.CHANGE)

    /** Whether [category] asks the user, given separate [confirmSend] and [confirmChange] toggles. */
    fun asks(category: RiskCategory, confirmSend: Boolean, confirmChange: Boolean = confirmSend): Boolean = when (category) {
        RiskCategory.MONEY, RiskCategory.SECURITY, RiskCategory.DELETE -> true
        RiskCategory.SEND -> confirmSend
        RiskCategory.CHANGE -> confirmChange
    }
}

/**
 * [inner], except that a confirmation [ConfirmPolicy] does not ask for passes without a card. [confirmSend] and
 * [confirmChange] are read at each confirmation, so taint a run picks up on the way (third-party text) turns the
 * popups back on at once.
 *
 * A SEND is skipped only when [confirmSend] is off AND the call claimed user_authorized ([claimed], see [forClaim]):
 * the user's own message fixed the recipient and content.
 */
class ConfirmPolicyGate(
    private val inner: UserGate,
    private val claimed: Boolean = false,
    private val confirmChange: () -> Boolean = { true },
    private val confirmSend: () -> Boolean,
) : UserGate {
    /** Secondary constructor keeping single-lambda callers compatible. */
    constructor(
        inner: UserGate,
        claimed: Boolean = false,
        confirmSend: () -> Boolean,
    ) : this(inner, claimed, confirmChange = confirmSend, confirmSend = confirmSend)

    /** This gate for one call: [userAuthorized] is whether that call claimed user_authorized. */
    fun forClaim(userAuthorized: Boolean): ConfirmPolicyGate =
        if (userAuthorized == claimed) this else ConfirmPolicyGate(inner, userAuthorized, confirmChange, confirmSend)

    override suspend fun confirm(category: RiskCategory, summary: String): Boolean = when {
        category == RiskCategory.SEND && !claimed -> inner.confirm(category, summary)
        ConfirmPolicy.asks(category, confirmSend(), confirmChange()) -> inner.confirm(category, summary)
        else -> true
    }

    override suspend fun ask(question: String, options: List<String>): String = inner.ask(question, options)

    override suspend fun handToUser(reason: String) = inner.handToUser(reason)
}
