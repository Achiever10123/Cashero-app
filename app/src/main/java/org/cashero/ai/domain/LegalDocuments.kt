package org.cashero.ai.domain

data class LegalSection(
    val id: String,
    val shortLabel: String,
    val title: String,
    val body: String,
)

object LegalDocuments {
    const val CURRENT_TERMS_VERSION = "2026-12"
    const val EFFECTIVE_DATE = "December 2026"

    val PRIVACY_SECTIONS: List<LegalSection> = listOf(
        LegalSection(
            id = "storage",
            shortLabel = "Device storage",
            title = "1. Local-First Storage",
            body = "Cashero AI stores your financial records (expenses, income, payouts, budgets, savings goals, recurring rules, and freelancer invoices) locally on your device. We do not sell, rent, or trade your personal financial data.",
        ),
        LegalSection(
            id = "account",
            shortLabel = "Sign-in",
            title = "2. Account Sign-In",
            body = "When you sign in with Google or email and password, Firebase Authentication processes your account credentials and basic profile identifiers over encrypted connections strictly to authenticate you and associate your cloud workspace.",
        ),
        LegalSection(
            id = "quotes",
            shortLabel = "Network",
            title = "3. Optional Quotes Network Request",
            body = "When the Dashboard loads, Cashero AI may request a random inspirational quote from ZenQuotes (zenquotes.io). No personal or financial data is sent with this request.",
        ),
        LegalSection(
            id = "notifications",
            shortLabel = "Alerts",
            title = "4. Notifications",
            body = "If you grant notification permission, alerts for budget limits, unusual spending, recurring bills, and goal milestones are generated locally on your device. You can turn them off anytime in Budgets & alerts or Android system settings.",
        ),
        LegalSection(
            id = "security",
            shortLabel = "Security",
            title = "5. Security",
            body = "PIN lock uses salted PBKDF2-SHA256 hashing on your device. If you forget your PIN, you can recover access by verifying your account email. Always keep your exported JSON/CSV backups in a secure place.",
        ),
        LegalSection(
            id = "cloud",
            shortLabel = "Cloud & AI",
            title = "6. Optional Cloud Features",
            body = "If cloud sign-in, sync, or AI assistant services are enabled, only the data required for those features is transmitted over encrypted connections under your explicit consent.",
        ),
        LegalSection(
            id = "control",
            shortLabel = "Your control",
            title = "7. Your Control",
            body = "You can export or delete your records at any time from Settings. Uninstalling the app removes local data stored inside the app.",
        ),
    )

    val TERMS_SECTIONS: List<LegalSection> = listOf(
        LegalSection(
            id = "acceptance",
            shortLabel = "Using Cashero",
            title = "1. Acceptance of Terms",
            body = "By using Cashero AI, you agree to these Terms of Service. If you do not agree, please discontinue use of the application.",
        ),
        LegalSection(
            id = "accounts",
            shortLabel = "Accounts",
            title = "2. Accounts & Responsibility",
            body = "If you create an account with Google or email and password, you are responsible for maintaining the confidentiality of your sign-in credentials and for activity performed under your account.",
        ),
        LegalSection(
            id = "advice",
            shortLabel = "Disclaimer",
            title = "3. Not Financial or Tax Advice",
            body = "Cashero AI is a personal finance tracking, budgeting, and invoicing tool. All insights, tax reserve estimates, health scores, and automated suggestions are for informational purposes only and do not constitute professional financial, legal, or tax advice.",
        ),
        LegalSection(
            id = "backups",
            shortLabel = "Backups",
            title = "4. Accuracy & Backups",
            body = "You are responsible for verifying recorded amounts, exchange rates, invoice totals, and tax calculations. Because data is stored locally, we recommend creating periodic JSON or CSV backups.",
        ),
        LegalSection(
            id = "use",
            shortLabel = "Acceptable use",
            title = "5. Acceptable Use",
            body = "You agree to use Cashero AI only for lawful personal or business recordkeeping purposes.",
        ),
        LegalSection(
            id = "liability",
            shortLabel = "Limitations",
            title = "6. No Warranty & Limitation of Liability",
            body = "Cashero AI is provided \"as is\" without warranties of any kind. To the maximum extent permitted by law, the developers are not liable for any financial loss, missed payment, or data loss arising from use of the app.",
        ),
        LegalSection(
            id = "updates",
            shortLabel = "Updates",
            title = "7. Updates to Terms",
            body = "We may update these Terms from time to time. Continued use after updates constitutes acceptance of the revised Terms.",
        ),
    )

    val PRIVACY_POLICY_TEXT: String = buildString {
        appendLine("Effective Date: $EFFECTIVE_DATE")
        PRIVACY_SECTIONS.forEach { section ->
            appendLine()
            appendLine(section.title)
            appendLine(section.body)
        }
    }

    val TERMS_OF_SERVICE_TEXT: String = buildString {
        appendLine("Effective Date: $EFFECTIVE_DATE")
        TERMS_SECTIONS.forEach { section ->
            appendLine()
            appendLine(section.title)
            appendLine(section.body)
        }
    }
}
