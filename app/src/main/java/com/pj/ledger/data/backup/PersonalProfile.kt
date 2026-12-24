package com.pj.ledger.data.backup

import com.pj.ledger.data.local.entity.*
import com.pj.ledger.domain.calculator.toNzdCents
import com.pj.ledger.domain.model.*
import java.time.LocalDate
import kotlinx.serialization.json.*

internal data class ProfileDates(val firstPayment: LocalDate? = null, val earned: LocalDate? = null)

private fun JsonObject.str(key: String) = get(key)?.jsonPrimitive?.contentOrNull
private fun JsonObject.required(key: String) = requireNotNull(str(key)).also { require(it.isNotBlank()) }
private fun JsonObject.child(key: String) = get(key)?.takeUnless { it is JsonNull }?.jsonObject
private fun JsonObject.rows(key: String) = get(key)?.jsonArray.orEmpty().map { it.jsonObject }
private fun JsonObject.money(key: String) = str(key)?.let {
    require(it.matches(Regex("[0-9]{1,12}([.][0-9]{1,2})?")))
    it.toBigDecimal().toNzdCents()
}
private fun JsonObject.freq(key: String) = Frequency.valueOf(required(key).uppercase())
private fun JsonObject.number(key: String) = required(key).toInt()
private fun JsonObject.flag(key: String) = required(key).toBooleanStrict()

/** Map the original NZD profile to typed candidates, never to startup records. */
internal class PersonalProfile(private val doc: JsonObject, private val dates: ProfileDates) {
    val warnings = mutableMapOf<String, String>()
    val needsReview = mutableSetOf<String>()
    val deferred = mutableListOf<String>()
    private val tables = linkedMapOf<String, MutableList<JsonObject>>()

    private inline fun <reified T> offer(table: String, row: T, review: String? = null,
        manual: Boolean = false) {
        val obj = archiveJson.encodeToJsonElement(row).jsonObject
        tables.getOrPut(table) { mutableListOf() }.add(obj)
        val token = "$table/" + obj.getValue(primaryKeys.getValue(table)).jsonPrimitive.content
        if (review != null) warnings[token] = review
        if (manual) needsReview.add(token)
    }

    private fun defer(label: String, data: JsonElement?) {
        if (data != null && data !is JsonNull) deferred.add("$label · $data")
    }

    fun map(): JsonObject {
        require(doc["schemaVersion"] == JsonPrimitive(1) && doc.str("currency") == "NZD")
        require(doc.required("moneyUnit").startsWith("NZD dollars", ignoreCase = true))
        val payroll = doc.child("payroll")
        val loan = doc.child("debts")?.child("studentLoan")
        val leave = doc.child("daysInLieu")
        if (payroll != null) {
            val annualExtra = Math.multiplyExact(loan?.money("extraMonthly") ?: 0L, 12L)
            offer("payroll", PayrollSettings(
                employeeBps = Math.toIntExact(requireNotNull(payroll.money("employeeKiwiSaverPercent"))),
                employerBps = payroll.money("employerMatchPercent")?.let { Math.toIntExact(it) },
                loanBalance = loan?.money("balance"), voluntary = annualExtra,
                eligibilityMonths = leave?.child("cashOut")?.number("minimumMonthsHeld") ?: 12
            ), "Review the student balance and annual voluntary repayments. Employer contributions stay separate.")
        } else defer("Student loan needs payroll settings", loan)
        for (job in doc.rows("employment")) {
            val start = job.required("from")
            val call = job.child("onCall")
            offer("jobs", Employment("role:$start", job.required("name"), "Role unspecified",
                start, job.str("to"), requireNotNull(job.money("annualBaseNZD")), job.money("hourly"),
                job.str("estimatedHoursPerWeek"), call?.money("payment") ?: 0L,
                Frequency.WEEKLY, call?.number("everyWeeks") ?: 1,
                if (job.str("to") == null) payroll?.money("otherTaxableAnnual") ?: 0L else 0L,
                estimated = job.str("estimatedHoursPerWeek") != null || !job.str("review").isNullOrBlank()).withRoleFields(),
                job.str("review") ?: if (job.str("estimatedHoursPerWeek") != null)
                    "Weekly hours are estimated. Salary is already annualised." else null)
        }
        for (row in doc.rows("nonTaxableIncome")) {
            val name = row.required("name")
            offer("income", IncomeEntity("income:$name", name, row.money("amount"), row.freq("freq"),
                IncomeStatus.valueOf(row.required("status").uppercase()), 1, null, null, null))
        }
        leave?.child("recordedRelease")?.let { grant ->
            val date = grant.str("earnedDate")?.let(LocalDate::parse) ?: dates.earned
            if (date == null) defer("Leave needs an earned date and remaining balance check", grant)
            else offer("leave", LeaveGrant("release:recorded", grant.required("name"), date.toString(),
                grant.number("days"), grant.str("status").equals("approved", true)),
                "Include only if these days are still held and have not been paid or used.", manual = true)
        }
        for (key in listOf("releaseCadence", "upgradeCadence")) {
            val cadence = leave?.child(key) ?: continue
            val weeks = cadence.str("everyWeeks")?.toIntOrNull()
            if (weeks == null) defer("Choose a future cadence", cadence)
            else offer("cadences", LeaveCadence("cadence:$key", if (key == "releaseCadence") "Release" else "Upgrade",
                cadence.number("days"), weeks), "Forecast only. No leave or cash is posted.")
        }
        defer("Leave terms for review", leave?.get("cashOut"))
        val assets = doc.child("assets")
        val accounts = assets?.rows("accounts").orEmpty()
        for (a in accounts) {
            val kind = when (a.required("category").lowercase()) {
                "cash" -> AssetKind.CASH
                "savings" -> AssetKind.SAVINGS
                "investment" -> AssetKind.INVESTMENT
                else -> AssetKind.OTHER
            }
            offer("assets", Asset(a.required("id"), a.required("name"), kind, a.money("amount"), false))
        }
        assets?.child("kiwiSaver")?.let {
            offer("assets", Asset("profile:kiwisaver", "KiwiSaver", AssetKind.KIWISAVER, it.money("balance"),
                it.flag("estimated")), "Check balance as of " + it.str("asOf"))
        }
        assets?.child("vehicle")?.let {
            offer("assets", Asset("profile:vehicle", it.required("name"), AssetKind.VEHICLE, it.money("currentValue"), false))
        }
        val mortgage = doc.child("debts")?.child("mortgage")
        val due = dates.firstPayment
        val mortgageId = "profile:mortgage"
        val proposed = mortgage != null && !mortgage.flag("includeInActualNetWorth")
        val includeMortgage = proposed && due != null
        if (mortgage != null && includeMortgage) {
            val principal = requireNotNull(mortgage.money("principal"))
            offer("debts", Debt(mortgageId, "Proposed mortgage", DebtKind.MORTGAGE, principal, principal,
                Math.toIntExact(requireNotNull(mortgage.money("annualRatePercent"))),
                requireNotNull(mortgage.money("payment")), 0L, mortgage.freq("frequency"), due.toEpochDay(),
                Math.multiplyExact(12, mortgage.number("termYears")), null, null, true,
                mortgage.flag("includeInBudget"), null),
                "Provisional terms. Exclude duplicate manual payments. Verify the fixed expiry separately.", manual = true)
        } else defer("Mortgage needs a first due date or confirmed principal", mortgage)
        assets?.child("home")?.let {
            if (!it.flag("owned")) offer("assets", Asset("profile:home", "Home", AssetKind.PROPERTY,
                it.money("actualValue"), false, mortgageId.takeIf { includeMortgage }),
                "Pending ownership. Planning valuations are excluded from actuals.", manual = includeMortgage)
            defer("Home valuation and ownership assumptions", it)
        }
        defer("Card terms require a verified balance and repayment details", doc.child("debts")?.get("creditCard"))
        for (key in listOf("budgetFromSavedPlan", "budgetFromEarlierRecordsToReview")) {
            for (row in doc.rows(key)) {
                val earlier = key == "budgetFromEarlierRecordsToReview"
                val name = row.required("name")
                val cat = row.required("cat")
                if (name.contains("mortgage", true) || cat.equals("mortgage", true)) {
                    defer("Check against debt payment before adding", row)
                    continue
                }
                offer("expenses", Expense(row.required("id"), name, cat, row.money("amount"), row.freq("freq"),
                    paused = !earlier && !row.flag("enabled")),
                    if (earlier) "Older budget. Check for duplicates before including." else "Saved budget. Check this cost is still current.",
                    manual = earlier)
            }
        }
        for (row in doc.rows("goalsToReview")) {
            val asset = row.str("linkedAssetId")
            val contribution = row.money("plannedContribution") ?: row.money("contribution")
            val investment = accounts.find { it.str("id") == asset }?.str("category").equals("investment", true)
            val name = row.required("name")
            offer("goals", Goal("goal:$name", name, requireNotNull(row.money("target")), null,
                contribution ?: 0L, row.str("frequency")?.let { Frequency.valueOf(it.uppercase()) } ?: Frequency.MONTHLY,
                investment = investment, assetId = asset),
                "Review target and select the linked asset. " + if (contribution == null)
                    "Include only to start with contributions paused (zero)." else row.str("review").orEmpty(),
                manual = true)
        }
        scenarios(doc.child("scenariosOnly"), includeMortgage)
        for (key in listOf("expenseReviewNotes", "proposedOneOffCosts", "incomeTargetsOnly",
            "scenariosOnly", "goalsToReview")) defer("Original assumptions · $key", doc[key])
        return buildJsonObject {
            put("profileVersion", 1)
            tables.forEach { (name, rows) -> put(name, JsonArray(rows)) }
        }
    }

    private fun scenarios(options: JsonObject?, mortgage: Boolean) {
        if (options == null) return
        val date = LocalDate.parse(doc.required("asOf")).toEpochDay()
        fun add(kind: Change, value: Long? = null, link: String? = null, asset: String? = null) {
            offer("scenarios", Scenario("profile:" + kind.name, kind.label, kind, date, value, link, asset),
                "Hypothetical only. Saved disabled. Verify date and eligibility.", manual = link != null)
        }
        if (options.str("studentLoanPaidOff") == "true") add(Change.STUDENT)
        options.money("kiwiSaverContributionPercent")?.let { add(Change.KIWISAVER, it) }
        options.money("alternativeInvestingMonthly")?.let { add(Change.INVEST, it) }
        if (mortgage) {
            options.money("proposedMortgageFortnightly")?.let { add(Change.PAYMENT, it, "profile:mortgage") }
            options.money("possibleFirstHomeWithdrawal")?.let {
                add(Change.WITHDRAW, it, "profile:mortgage", "profile:kiwisaver")
            }
        }
    }
}
