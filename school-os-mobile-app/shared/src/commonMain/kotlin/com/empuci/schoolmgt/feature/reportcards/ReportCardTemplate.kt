package com.empuci.schoolmgt.feature.reportcards

internal val REPORT_TEMPLATE = """
<!doctype html>
<html lang="@@LOCALE@@"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta http-equiv="Content-Security-Policy" content="default-src 'none'; img-src data: https:; style-src 'unsafe-inline'; font-src data:">
<title>@@TITLE@@</title>
<style>
@page { size:A4 portrait; margin:12mm 12mm 14mm; }
* { box-sizing:border-box; }
html,body { margin:0; padding:0; color:#172033; background:white; }
body { font-family:'@@FONT@@',Arial,'DejaVu Sans',sans-serif; font-size:9pt; line-height:1.35; -webkit-print-color-adjust:exact; print-color-adjust:exact; }
main { position:relative; z-index:1; }
.header { border-top:6px solid @@PRIMARY@@; border-radius:3px; text-align:center; padding-top:10px; margin-bottom:12px; }
.school { font-size:20pt; font-weight:700; color:@@PRIMARY@@; margin:0; }
.motto { color:#475569; margin:3px 0; }
.contact { font-size:8pt; color:#64748b; }
.logo { max-width:70px; max-height:56px; object-fit:contain; margin-bottom:5px; }
.banner { background:@@PRIMARY@@; color:white; padding:7px; border-radius:3px; text-align:center; font-size:9pt; }
.banner b { letter-spacing:2px; margin-right:10px; }
.status { font-size:8pt; border-bottom:2px solid @@ACCENT@@; padding:5px 0; text-align:right; color:@@PRIMARY@@; }
.identity { width:100%; border:1px solid #cbd5e1; border-radius:3px; margin-top:9px; }
.identity td { vertical-align:top; }
.identity .profile { padding:10px; width:55%; }
.student { font-size:13pt; font-weight:700; margin-bottom:3px; }
.identity .summary { width:45%; padding:0; }
.summary table { width:100%; height:100%; border-collapse:collapse; }
.summary td { border:1px solid #dbe2ed; padding:7px; width:50%; }
small { display:block; font-size:7pt; font-weight:400; }
.summary small { color:#64748b; text-transform:uppercase; letter-spacing:.6px; }
.summary strong { display:block; font-size:15pt; color:@@PRIMARY@@; }
.muted { color:#64748b; }
h2 { font-size:9pt; color:@@PRIMARY@@; letter-spacing:1.3px; text-transform:uppercase; margin:13px 0 5px; break-after:avoid; page-break-after:avoid; }
h3 { margin:8px 0 3px; font-size:10pt; }
table { width:100%; border-collapse:collapse; }
th { background:@@PRIMARY@@; color:white; padding:6px 5px; text-align:center; font-size:8pt; }
td { padding:5px 6px; }
thead { display:table-header-group; }
tr { break-inside:avoid; page-break-inside:avoid; }
tbody tr:nth-child(even) { background:@@BACKGROUND@@; }
.scores { border:1px solid #dbe2ed; table-layout:fixed; }
.scores td { text-align:center; overflow-wrap:anywhere; }
.scores td:first-child,.scores th:first-child { text-align:left; width:30%; }
.scores td:last-child { color:@@PRIMARY@@; }
.attendance { border-spacing:5px 0; border-collapse:separate; table-layout:fixed; }
.attendance td { border:1px solid #cbd5e1; border-radius:3px; text-align:center; padding:6px 3px; background:white; }
.attendance strong { display:block; font-size:14pt; }
.attendance small { font-size:6.8pt; text-transform:uppercase; color:#64748b; }
.attendance td:last-child { background:@@PRIMARY@@; color:white; border-color:@@PRIMARY@@; }
.attendance td:last-child small { color:white; }
.two { width:100%; table-layout:fixed; }
.two>tbody>tr { background:white; }
.two>tbody>tr>td { padding:0 0 0 8px; width:50%; vertical-align:top; }
.two>tbody>tr>td:first-child { padding:0 8px 0 0; }
.two table { border:1px solid #dbe2ed; font-size:8.5pt; }
.two table td:last-child { text-align:right; color:@@PRIMARY@@; overflow-wrap:anywhere; }
.remark { border:1px solid #cbd5e1; border-left:3px solid @@SECONDARY@@; border-radius:3px; padding:8px; min-height:48px; margin-bottom:6px; break-inside:avoid; page-break-inside:avoid; }
.remark small { text-transform:uppercase; color:#64748b; margin-bottom:3px; letter-spacing:.6px; }
.signatures { margin-top:24px; width:100%; table-layout:fixed; }
.signatures td { text-align:center; vertical-align:bottom; width:50%; padding:8px 16px; }
.signatures span { display:block; border-top:1px solid #334155; padding-top:4px; }
footer { border-top:1px solid #dbe2ed; margin-top:22px; padding-top:5px; font-size:7pt; color:#64748b; overflow-wrap:anywhere; }
.watermark { position:fixed; top:40%; left:0; width:100%; transform:rotate(-32deg); color:@@PRIMARY@@; opacity:.065; text-align:center; font-size:31pt; font-weight:700; z-index:0; pointer-events:none; }
p { margin:5px 0; }
@media screen { body { padding:14px; max-width:800px; margin:auto; } }
</style></head><body>
<div class="watermark">@@WATERMARK@@</div>
<main>
<header class="header">@@LOGO@@<div class="school">@@SCHOOL@@</div><div class="motto">@@MOTTO@@</div><div class="contact">@@CONTACT@@</div></header>
<div class="banner"><b>TERMINAL REPORT CARD</b> @@TERM@@ · @@SESSION@@</div>
<div class="status">@@STATUS@@</div>
<table class="identity"><tr><td class="profile"><div class="student">@@STUDENT@@</div>@@IDENTITY@@</td><td class="summary"><table>@@SUMMARY@@</table></td></tr></table>
<h2>Academic performance</h2>@@ACADEMIC@@
<h2>Attendance</h2><table class="attendance">@@ATTENDANCE@@</table>
<table class="two"><tr><td><h2>Skills and conduct</h2>@@SKILLS@@</td><td><h2>Class statistics</h2>@@STATISTICS@@</td></tr></table>
<h2>Remarks</h2>
<div class="remark"><small>Class teacher's remark</small>@@TEACHER_REMARK@@</div>
<div class="remark"><small>Principal's remark</small>@@PRINCIPAL_REMARK@@</div>
<table class="signatures"><tr><td><span>@@TEACHER_NAME@@</span><small>Class teacher</small></td><td><span>Principal</span><small>Signature</small></td></tr></table>
<footer>@@FOOTER@@</footer>
</main></body></html>

""".trimIndent()
