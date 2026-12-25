package org.cashero.ai.domain

object LegalDocuments {
    const val CURRENT_TERMS_VERSION = "2026-12"
    const val EFFECTIVE_DATE = "December 2026"

    const val PRIVACY_POLICY_TEXT = """
Effective Date: December 2026

1. Local-First Storage
Cashero AI stores your financial records (expenses, income, payouts, budgets, savings goals, recurring rules, and freelancer invoices) locally on your device. We do not sell, rent, or trade your personal financial data.

2. Account Sign-In
When you sign in with Google or email and password, Firebase Authentication processes your account credentials and basic profile identifiers over encrypted connections strictly to authenticate you and associate your cloud workspace.

3. Optional Quotes Network Request
When the Dashboard loads, Cashero AI may request a random inspirational quote from ZenQuotes (zenquotes.io). No personal or financial data is sent with this request.

4. Notifications
If you grant notification permission, alerts for budget limits, unusual spending, recurring bills, and goal milestones are generated locally on your device. You can turn them off anytime in Budgets & alerts or Android system settings.

5. Security
PIN lock uses salted PBKDF2-SHA256 hashing on your device. Always keep your 12-word recovery phrase and exported JSON/CSV backups in a secure place.

6. Optional Cloud Features
If cloud sign-in, sync, or AI assistant services are enabled, only the data required for those features is transmitted over encrypted connections under your explicit consent.

7. Your Control
You can export or delete your records at any time from Settings. Uninstalling the app removes local data stored inside the app.
"""

    const val TERMS_OF_SERVICE_TEXT = """
Effective Date: December 2026

1. Acceptance of Terms
By using Cashero AI, you agree to these Terms of Service. If you do not agree, please discontinue use of the application.

2. Accounts & Responsibility
If you create an account with Google or email and password, you are responsible for maintaining the confidentiality of your sign-in credentials and for activity performed under your account.

3. Not Financial or Tax Advice
Cashero AI is a personal finance tracking, budgeting, and invoicing tool. All insights, tax reserve estimates, health scores, and automated suggestions are for informational purposes only and do not constitute professional financial, legal, or tax advice.

4. Accuracy & Backups
You are responsible for verifying recorded amounts, exchange rates, invoice totals, and tax calculations. Because data is stored locally, we recommend creating periodic JSON or CSV backups.

5. Acceptable Use
You agree to use Cashero AI only for lawful personal or business recordkeeping purposes.

6. No Warranty & Limitation of Liability
Cashero AI is provided "as is" without warranties of any kind. To the maximum extent permitted by law, the developers are not liable for any financial loss, missed payment, or data loss arising from use of the app.

7. Updates to Terms
We may update these Terms from time to time. Continued use after updates constitutes acceptance of the revised Terms.
"""
}
