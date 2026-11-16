package com.empuci.schoolmgt.feature.finance.presentation

import com.empuci.schoolmgt.feature.finance.data.*
import com.empuci.schoolmgt.feature.settings.setting
import com.empuci.schoolmgt.feature.settings.schoolTimestamp
import com.empuci.schoolmgt.feature.reportcards.esc
import com.empuci.schoolmgt.feature.reportcards.obj
import com.empuci.schoolmgt.feature.reportcards.text

/** Structured server amounts only. No bill allocations or student identity are inferred. */
internal fun receiptHtml(receipt: FinanceReceipt, tx: FinanceTransaction?): String {
    val org = receipt.organization
    val config = org?.get("brandingConfig").obj()
    val school = config?.get("school").obj()
    val assets = config?.get("assets").obj()
    val theme = config?.get("theme").obj()
    val name = school.text("name").ifBlank { org.text("name").ifBlank { "School payment receipt" } }
    val primary = theme.text("primaryColor").takeIf { Regex("#[0-9a-fA-F]{6}").matches(it) } ?: "#173D64"
    val logo = assets.text("logo").takeIf {
        Regex("data:image/(png|jpeg|webp);base64,[A-Za-z0-9+/=]+").matches(it) ||
            (it.startsWith("https://") && it.none { c -> c.isWhitespace() || c.code in listOf(34,39,60,62,92) })
    }
    fun row(label: String, value: String) = "<tr><td class='muted'>${esc(label)}</td><td>${esc(value.ifBlank { "—" })}</td></tr>"
    val currency=config?.setting("localization.currencySymbol")?.ifBlank{config.setting("localization.currency","NGN")}?:"NGN"
    val amount = receipt.amount?.let { "$currency ${it.display()}" } ?: "Unavailable"
    val rows = receipt.items.joinToString("") { (label, value) ->
        row(label,value?.let { "$currency ${it.display()}" } ?: "Unavailable")
    }
    val status = receipt.status.takeUnless { it == "UNKNOWN" } ?: tx?.status ?: "Unavailable"
    return """<!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
<style>
@page { size:A4; margin:16mm; } * { box-sizing:border-box; }
body { font:12px Arial,sans-serif; color:#1b2836; margin:0; background:white; }
header { border-bottom:4px solid $primary; padding-bottom:20px; } h1 { font-size:25px; color:$primary; margin:8px 0; }
h2 { font-size:18px; letter-spacing:2px; } .logo { max-height:65px; max-width:150px; }
.muted { color:#556574; } .total { background:$primary; color:white; padding:22px; margin:24px 0; border-radius:10px; }
.total strong { display:block; font-size:28px; margin-top:8px; }
table { width:100%; border-collapse:collapse; table-layout:fixed; } td { padding:11px 8px; border-bottom:1px solid #dce3ea; overflow-wrap:anywhere; vertical-align:top; } td:first-child { width:38%; }
tr { break-inside:avoid; } thead { display:table-header-group; } footer { margin-top:30px; border-top:1px solid #dce3ea; padding-top:14px; }
.watermark { position:fixed; top:42%; left:0; width:100%; text-align:center; transform:rotate(-30deg); opacity:.06; font-size:36px; z-index:-1; }
</style></head><body>
<div class="watermark">${esc(assets.text("watermark"))}</div>
<header>${logo?.let { "<img class='logo' alt='School logo' src='${esc(it)}'>" }.orEmpty()}
<h1>${esc(name)}</h1><p class="muted">${esc(school.text("motto"))}</p><h2>PAYMENT RECEIPT</h2></header>
<div class="total">AMOUNT RECEIVED<strong>${esc(amount)}</strong></div>
<table><tbody>${row("Payment reference",receipt.reference)}${row("Transaction ID",tx?.id.orEmpty())}
${row("Student name (fee paid for)",receiptStudentName(receipt,tx))}
${row("Payment method",receipt.method.replace('_',' '))}${row("Status",status.replace('_',' '))}
${row("Issued",config?.schoolTimestamp(receipt.issuedAt.orEmpty())?:readableFinanceDate(receipt.issuedAt))}</tbody></table>
<h2>FEE BREAKDOWN</h2><table><thead><tr><td>Fee</td><td>Allocated amount</td></tr></thead><tbody>
${rows.ifBlank { "<tr><td colspan='2'>No allocation breakdown was returned by the server.</td></tr>" }}</tbody></table>
<footer class="muted">Retain this receipt for your records. Amounts and allocations are supplied by the school server. Later refund or reversal adjustments may affect the ledger.</footer>
</body></html>"""
}
