package com.pj.ledger

import com.pj.ledger.data.backup.*
import com.pj.ledger.data.local.entity.*
import com.pj.ledger.data.repository.EmploymentRecords
import com.pj.ledger.domain.calculator.*
import com.pj.ledger.domain.model.Frequency
import java.time.LocalDate
import java.util.UUID
import org.junit.Assert.*
import org.junit.Test

class RecoveryTest {
    private val empty = Archive(3, emptyList(),
        emptyList(),
        emptyList(),
        emptyList(),
        emptyList(),
        emptyList(),
        emptyList(),
        emptyList(),
        emptyList(),
        emptyList(),
        emptyList(),
        emptyList(),
        emptyList())
    private val password = UUID.randomUUID().toString()
    private val record = Asset("demo", "Example", AssetKind.CASH, 105, false)
    private val original = empty.copy(assets = listOf(record))

    @Test fun restoredCareerPayrollOutlookAndWorthKeepTheirDistinctBases() {
        val ledger = original.copy(
            jobs = listOf(
                Employment("a", "Studio", "Artist", "2024-01", "2026-05", 5000000),
                Employment("b", "Studio", "Lead", "2026-06", null, 7000000)
            ),
            payroll = listOf(PayrollSettings(loanBalance = 100)),
            leave = listOf(LeaveGrant("g", "Cover", "2025-01-01", 3, true,
                taken = 1, paidDays = 1, paidDate = "2026-05-01", paidCents = 20000)),
            expenses = listOf(Expense("b", "Utility", "Water", 5000, Frequency.MONTHLY))
        )
        val restored = Archive.decode(ledger.bytes())
        val today = LocalDate.of(2026, 6, 1)
        val records = EmploymentRecords(restored.jobs, restored.payroll.single(), restored.leave, restored.cadences)
        val months = OverviewInputs(records, emptyList(), restored.expenses, null).outlook(today)
        val now = months.first()
        val pay = requireNotNull(now.income.pay)
        assertEquals(1, records.grants.single().remaining())
        assertEquals(7000000L, now.income.current!!.totalCompensation(records.grants, today).yearlyCents())
        assertEquals(7020000L, pay.taxable)
        assertEquals(100L, pay.compulsory)
        assertEquals(pay.taxable, pay.takeHome + pay.tax + pay.levy + pay.employee + pay.compulsory + pay.additional)
        assertEquals(pay.takeHome - 60000L, now.savings!!.yearlyCents())
        assertTrue(months.drop(1).all { it.income.pay?.cashOut == 0L })
        assertEquals(now.savings!!.monthlyCents(), months.projectSavings().first().saved!!.monthlyCents())
        assertEquals(5L, NetWorth(restored.assets, restored.debts, records.settings?.loanBalance).net!!)
    }

    @Test fun legacyArchiveUpgradesButIncompleteNewArchiveFails() {
        val old = original.bytes().decodeToString().replace(",\"deposits\":[]", "")
        assertThrows(IllegalArgumentException::class.java) { Archive.decode(old.encodeToByteArray()) }
        assertEquals(original, Archive.decode(old.replace("\"version\":3", "\"version\":1").encodeToByteArray()))
    }

    @Test fun optionalOvertimeSurvivesRecoveryAndOldBackupsStayBlank() {
        val job = Employment("demo", "Example", "Engineer", "2025-01", null, 8000000, hourly = 3000)
        val old = original.copy(version = 2, jobs = listOf(job)).bytes().decodeToString()
            .replace(",\"overtimeHours\":null", "")
        assertNull(Archive.decode(old.encodeToByteArray()).jobs.single().overtimeHours)
        val next = original.copy(jobs = listOf(job.copy(overtimeHours = "3.25")))
        assertEquals(next, Archive.decode(next.bytes()))
    }

    @Test fun authenticatedAndRandomized() {
        val bytes = original.bytes()
        val encrypted = PortableFile.encrypt(bytes, password)
        assertFalse(encrypted.contentEquals(PortableFile.encrypt(bytes, password)))
        assertFalse(encrypted.decodeToString().contains("Example"))
        val (profile, decoded) = PortableFile.decrypt(encrypted, password)
        assertFalse(profile)
        assertEquals(original, Archive.decode(decoded))
        assertTrue(runCatching { PortableFile.decrypt(encrypted, password + "x") }.isFailure)
        val corrupt = encrypted.clone()
        val index = corrupt.size / 2
        corrupt[index] = (if (corrupt[index] == 65.toByte()) 66 else 65).toByte()
        assertTrue(runCatching { PortableFile.decrypt(corrupt, password) }.isFailure)
        assertTrue(runCatching { PortableFile.decrypt(encrypted.copyOf(50), password) }.isFailure)
    }

    @Test fun projectedAndMissingProfileValuesStaySeparate() {
        val data = """{"profileVersion":1,"notes":"deferred","assets":[{"id":"demo","name":"Older","centsNzd":"9.07"}]}""".encodeToByteArray()
        val preview = Profile.read(data, original)
        assertEquals(1, preview.deferred)
        assertEquals(original, preview.merge(original, emptyMap()))
        val next = preview.merge(original, mapOf("assets/demo" to setOf("cents")))
        assertEquals(record.copy(cents = 907), next.assets.single())
        assertEquals(next, Profile.read(data, next).merge(next, emptyMap()))
        val full = preview.merge(original, mapOf("assets/demo" to setOf("name", "cents")))
        assertTrue(Profile.read(data, full).rows.isEmpty())
        val missing = Profile.read("""{"profileVersion":1,"assets":[{"id":"demo","centsNzd":null}]}""".encodeToByteArray(), next)
        assertNull(missing.merge(next, mapOf("assets/demo" to setOf("cents"))).assets.single().cents)
    }

    @Test fun rejectsBadVersionsDuplicatesBrokenLinksAndFractionalCents() {
        assertThrows(IllegalArgumentException::class.java) { empty.copy(version = 4).validated() }
        assertThrows(IllegalArgumentException::class.java) { Archive.decode("{}".encodeToByteArray()) }
        assertThrows(IllegalArgumentException::class.java) { empty.copy(assets = listOf(record, record)).validated() }
        val bad = """{"profileVersion":1,"assets":[{"id":"demo","centsNzd":"1.005"}]}"""
        assertThrows(IllegalArgumentException::class.java) { Profile.read(bad.encodeToByteArray(), empty) }
        assertThrows(IllegalArgumentException::class.java) {
            empty.copy(assets = listOf(record.copy(kind = AssetKind.PROPERTY, mortgageId = "missing"))).validated()
        }
    }

    @Test fun csvQuotesAndNeutralisesSpreadsheetFormulas() {
        val text = empty.copy(categories = listOf(ExpenseCategory("=1,\"a\""))).csv("categories").decodeToString()
        assertEquals("name\r\n\"'=1,\"\"a\"\"\"\r\n", text)
    }
}
