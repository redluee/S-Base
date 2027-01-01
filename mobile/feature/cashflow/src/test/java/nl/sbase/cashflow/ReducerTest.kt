package nl.sbase.cashflow

import java.time.LocalDate
import nl.sbase.core.net.body
import org.junit.Assert.assertEquals
import org.junit.Test

/** What the live test cannot show because it depends on what was already on that server. */
class ReducerTest {
    private val sample = Sample()
    private val today = LocalDate.now()

    @Test fun `the KOR follows the last invoice until it is chosen`() {
        val made = sample.invoices[1].copy(id = -5, isKor = false)
        val change = CashflowChanges.saveInvoice(made, null, body("isKor" to false), true)
        assertEquals(false, reduceKor(Kor(), change)!!.usesKor)
        assertEquals(true, reduceKor(Kor(isChosen = true), change)!!.usesKor)
    }

    @Test fun `paying moves an invoice between the totals and back`() {
        val invoice = sample.invoices[1]
        val rows = sample.invoices.map { it.row() }
        val paid = CashflowChanges.markPaid(invoice, today)
        val after = reduceInvoices(rows, paid)!!
        assertEquals(Status.PAID, after.first { it.id == invoice.id }.status)
        val clients = reduceClients(sample.clients, paid)!!
        val before = sample.clients.first { it.id == invoice.clientId }
        assertEquals(sumAmounts(before.totalOpen, -invoice.total), clients.first { it.id == invoice.clientId }.totalOpen, 0.001)
        val deleted = reduceInvoices(rows, CashflowChanges.deleteInvoice(invoice))!!
        assertEquals(rows.size - 1, deleted.size)
    }
}
