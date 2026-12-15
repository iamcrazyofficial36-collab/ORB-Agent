package com.orb.agent

data class GuardResult(
    val allowed: Boolean,
    val reason: String
)

object PrivacyGuard {

    private val blockedPackageWords = listOf(
        "bank", "banking", "paytm", "phonepe",
        "gpay", "googlepay", "bhim", "wallet",
        "finance", "payment"
    )

    private val sensitiveScreenWords = listOf(
        "enter otp",
        "one time password",
        "verification code",
        "enter password",
        "confirm password",
        "card number",
        "cvv",
        "upi pin",
        "transaction pin",
        "security code"
    )

    private val paymentWords = Regex(
        "\\b(pay now|make payment|transfer money|send money|upi pin|enter cvv)\\b",
        RegexOption.IGNORE_CASE
    )

    fun inspect(
        packageName: String,
        screenText: String
    ): GuardResult {
        val pkg = packageName.lowercase()
        val screen = screenText.lowercase()

        if (blockedPackageWords.any { pkg.contains(it) }) {
            return GuardResult(
                false,
                "Sensitive financial app detected. ORB automation blocked."
            )
        }

        if (sensitiveScreenWords.any { screen.contains(it) }) {
            return GuardResult(
                false,
                "Password, OTP or sensitive information screen detected."
            )
        }

        if (paymentWords.containsMatchIn(screen)) {
            return GuardResult(
                false,
                "Payment-related screen detected. ORB automation blocked."
            )
        }

        return GuardResult(true, "Screen passed initial privacy checks.")
    }
}
