package com.empuci.schoolmgt.feature.finance.domain

/** Exact codes from the supplied Java controllers. Grants still come from PermissionEvaluator. */
object FinancePermissions {
    const val catalogue = "FEE_STRUCTURE_VIEW"
    const val manage = "FEE_STRUCTURE_MANAGE"
    const val edit = "FEE_UPDATE"
    const val bills = "FEE_VIEW"
    const val generate = "FEE_CREATE"
    const val payments = "PAYMENT_VIEW"
    const val record = "PAYMENT_RECORD"
    const val verify = "PAYMENT_UPDATE"
    const val reverse = "PAYMENT_REVERSE"
    const val refund = "PAYMENT_REFUND"
    const val receipt = "RECEIPT_VIEW"
    const val receiptGenerate = "RECEIPT_GENERATE"
    const val receiptPrint = "RECEIPT_PRINT"
    const val report = "FINANCIAL_REPORT_VIEW"
    val all = setOf(catalogue, manage, edit, bills, generate, payments, record, verify, reverse, refund, receipt, receiptGenerate, receiptPrint, report)
    fun visible(codes: Collection<String>) = codes.any { it in all }
}
