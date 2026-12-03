#!/usr/bin/env python3
"""Generate School-OS-User-Guide.docx and .pdf from the JSON-first handbook.

Sources:
  content/manifest.json and content/<slug>.json  - article text (derived from the frontend)
  content/data/permissions.json                   - permission catalogue
  assets/screenshots/*.png                        - genuine application captures
  screenshots/README.md                           - capture standard and coverage notes

Run: python scripts/generate-user-guide.py
"""

from __future__ import annotations

import html
import json
import re
import subprocess
import tempfile
from pathlib import Path

from docx import Document
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from docx.shared import Inches, Pt, RGBColor

DOC_ROOT = Path(__file__).resolve().parents[1]
CONTENT = DOC_ROOT / "content"
SCREENSHOTS = DOC_ROOT / "assets" / "screenshots"
DOCX_OUT = DOC_ROOT / "School-OS-User-Guide.docx"
PDF_OUT = DOC_ROOT / "School-OS-User-Guide.pdf"
HTML_OUT = Path(tempfile.gettempdir()) / "school-os-user-guide.html"
TITLE = "School OS User Guide"
EDITION = "Edition 1.2 - 3 December 2026"
SUBTITLE = "How the app is organised, who sees what, and what to do first."

BRAND = "#039C88"
INK = "#0B1F1C"
MUTED = "#4B5563"


def load_json(path: Path):
    return json.loads(path.read_text(encoding="utf-8"))


def clean_inline(text: str) -> str:
    """Turn the handbook's tiny inline markup into readable guide text."""
    if not text:
        return ""
    text = str(text)
    text = re.sub(r"\[([^\]]+)\]\(#/[^)]*\)", r"\1", text)
    text = text.replace("\\_", "_").replace("\\*", "*")
    text = re.sub(r"\*\*(.+?)\*\*", r"\1", text)
    text = re.sub(r"`(.+?)`", r"\1", text)
    text = re.sub(r"(?<!\*)\*(?!\*)(.+?)(?<!\*)\*(?!\*)", r"\1", text)
    text = text.replace("⟦inline⟧", "")
    return text


def inline_html(text: str) -> str:
    """Markup-to-HTML for the PDF build. Escapes first, then applies the four allowed forms."""
    if not text:
        return ""
    value = html.escape(str(text), quote=False)
    value = value.replace("\\_", "_")
    value = re.sub(r"\[([^\]]+)\]\(#/[^)]*\)", r'<span class="xref">\1</span>', value)
    value = re.sub(r"\*\*(.+?)\*\*", r"<strong>\1</strong>", value)
    value = re.sub(r"`(.+?)`", r"<code>\1</code>", value)
    value = re.sub(r"(?<!\*)\*(?!\*)(.+?)(?<!\*)\*(?!\*)", r"<em>\1</em>", value)
    value = value.replace("⟦inline⟧", "")
    return value


def add_runs(paragraph, text: str) -> None:
    """Add inline markup as Word runs."""
    pattern = re.compile(
        r"(\*\*.+?\*\*|`[^`]+`|\[[^\]]+\]\(#/[^)]*\)|(?<!\*)\*(?!\*).+?(?<!\*)\*(?!\*))"
    )
    for part in pattern.split(str(text)):
        if not part:
            continue
        bold = italic = code = False
        if part.startswith("**") and part.endswith("**"):
            part, bold = part[2:-2], True
        elif part.startswith("`") and part.endswith("`"):
            part, code = part[1:-1], True
        elif part.startswith("[") and "](#/" in part:
            part = re.sub(r"^\[([^\]]+)\]\(#/[^)]*\)$", r"\1", part)
        elif part.startswith("*") and part.endswith("*"):
            part, italic = part[1:-1], True
        part = part.replace("\\_", "_").replace("⟦inline⟧", "")
        run = paragraph.add_run(part)
        run.bold = bold
        run.italic = italic
        if code:
            run.font.name = "Consolas"
            run.font.size = Pt(9)


def screenshot_captions() -> dict[str, str]:
    """Read the figure markup in screenshots.json so captions match the handbook."""
    captions: dict[str, str] = {}
    path = CONTENT / "screenshots.json"
    if not path.exists():
        return captions
    for block in load_json(path).get("blocks", []):
        if block.get("type") != "code":
            continue
        code = str(block.get("text", ""))
        for match in re.finditer(
            r'<img[^>]+src="assets/screenshots/([^"]+)"[^>]*>.*?<figcaption>(.*?)</figcaption>',
            code,
            re.S,
        ):
            filename, caption = match.group(1), match.group(2)
            caption = re.sub(r"<[^>]+>", "", caption)
            captions[filename] = clean_inline(caption).strip()
    return captions


def load_articles():
    manifest = load_json(CONTENT / "manifest.json")
    articles = []
    for entry in sorted(manifest, key=lambda item: item.get("order", 0)):
        slug = entry.get("slug")
        path = CONTENT / f"{slug}.json"
        if not path.exists():
            continue
        article = load_json(path)
        article.update({k: v for k, v in entry.items() if k not in article})
        articles.append(article)
    return articles


WHATS_NEW = [
    (
        "Gate & student safety",
        "A staff Gate page records arrivals and departures, scans student ID cards, verifies pickup credentials, handles audited exceptional releases, and reports on-campus presence, late arrivals and reconciliation. Parents have a Child safety & pickup page for presence, temporary authorizations and movement history.",
    ),
    (
        "Report card designer and fee clearance",
        "Report cards can be designed from 11 built-in templates with configurable sections, colours, assessments, custom sections and class/branch assignments. Finalized cards keep their issued template version, and a School Owner can set fee-clearance rules that temporarily restrict parent access until applicable fees are cleared.",
    ),
    (
        "Student ID cards and photos",
        "Active students can have a profile photo and a printed ID card with a SCHOOL-OS-ID QR for Gate scans. Cards can be issued, reprinted, replaced or revoked; the QR identifies the student only and never replaces a verified pickup authorization.",
    ),
    (
        "Organization overview and lifecycle controls",
        "A grantable Organization overview gives whole-school counts, alerts and quick actions. Sessions now enforce one Active term at a time, and branches, staff, students and terms can be archived and restored instead of disappearing without history.",
    ),
    (
        "Permissions and contract updates",
        "The frontend catalogue now documents 198 permission codes, including gate/pickup, organization dashboard and report-card designer codes. The handbook now references the V19 API contract and notes the new gate, ID card, designer and fee-policy flows.",
    ),
]


# ---------------- DOCX ----------------

def shade_cell(cell, fill: str) -> None:
    tc_pr = cell._tc.get_or_add_tcPr()
    shd = OxmlElement("w:shd")
    shd.set(qn("w:fill"), fill)
    tc_pr.append(shd)


def add_page_number(paragraph) -> None:
    run = paragraph.add_run()
    begin = OxmlElement("w:fldChar")
    begin.set(qn("w:fldCharType"), "begin")
    instr = OxmlElement("w:instrText")
    instr.set(qn("xml:space"), "preserve")
    instr.text = " PAGE "
    end = OxmlElement("w:fldChar")
    end.set(qn("w:fldCharType"), "end")
    run._r.extend([begin, instr, end])


def docx_table(doc, headers, rows, widths=None):
    table = doc.add_table(rows=1, cols=len(headers))
    table.style = "Table Grid"
    for index, heading in enumerate(headers):
        cell = table.rows[0].cells[index]
        cell.text = clean_inline(str(heading))
        shade_cell(cell, "D9F2EE")
        for run in cell.paragraphs[0].runs:
            run.bold = True
            run.font.size = Pt(9)
    for row in rows:
        cells = table.add_row().cells
        for index, value in enumerate(row[: len(headers)]):
            cells[index].text = clean_inline(str(value or ""))
            for paragraph in cells[index].paragraphs:
                for run in paragraph.runs:
                    run.font.size = Pt(9)
    doc.add_paragraph()
    return table


def render_block_docx(doc, block) -> None:
    kind = block.get("type")
    if kind in ("hero", "heading"):
        level = 1 if kind == "hero" else int(block.get("level", 2))
        title = block.get("title") or block.get("text") or ""
        if title:
            doc.add_heading(clean_inline(title), level=min(max(level, 2), 4))
        if kind == "hero" and block.get("text"):
            add_runs(doc.add_paragraph(), block["text"])
        for action in block.get("actions", []) or []:
            doc.add_paragraph(f"- {action.get('label', '')}", style="List Bullet")
    elif kind in ("lead", "paragraph"):
        if block.get("text"):
            add_runs(doc.add_paragraph(), block["text"])
    elif kind == "callout":
        paragraph = doc.add_paragraph()
        run = paragraph.add_run(f"{clean_inline(block.get('title', 'Note'))}: ")
        run.bold = True
        run.font.color.rgb = RGBColor(3, 156, 136)
        for text in block.get("paragraphs", []) or []:
            add_runs(doc.add_paragraph(), text)
    elif kind == "table":
        docx_table(doc, block.get("headers", []), block.get("rows", []))
    elif kind in ("list", "steps", "checklist"):
        items = block.get("items", []) or block.get("steps", []) or []
        for index, item in enumerate(items, 1):
            if isinstance(item, dict):
                label = clean_inline(item.get("title", ""))
                meta = clean_inline(item.get("meta", ""))
                text = f"{label} - {meta}" if meta else label
                if item.get("optional"):
                    text += " (optional)"
            else:
                text = clean_inline(str(item))
                label = text
            style = "List Number" if (kind in ("steps", "checklist") or block.get("ordered")) else "List Bullet"
            add_runs(doc.add_paragraph(style=style), text)
    elif kind == "faq":
        for item in block.get("items", []) or []:
            paragraph = doc.add_paragraph()
            run = paragraph.add_run(clean_inline(item.get("summary", "")))
            run.bold = True
            add_runs(doc.add_paragraph(), item.get("body", ""))
    elif kind in ("cardGrid", "twoCol"):
        for card in block.get("cards", []) or []:
            paragraph = doc.add_paragraph()
            run = paragraph.add_run(clean_inline(card.get("title", "")))
            run.bold = True
            add_runs(doc.add_paragraph(), card.get("body", ""))
    elif kind == "figure":
        src = block.get("src", "")
        path = DOC_ROOT / src
        if path.suffix.lower() in (".png", ".jpg", ".jpeg") and path.exists():
            doc.add_picture(str(path), width=Inches(5.8))
            doc.paragraphs[-1].alignment = WD_ALIGN_PARAGRAPH.CENTER
        elif src:
            doc.add_paragraph(f"[Diagram: {clean_inline(block.get('alt', src))}]")
        if block.get("caption"):
            caption = doc.add_paragraph()
            run = caption.add_run(clean_inline(block["caption"]))
            run.italic = True
            run.font.size = Pt(9)
    elif kind == "code":
        for line in str(block.get("text", "")).splitlines() or [""]:
            paragraph = doc.add_paragraph()
            run = paragraph.add_run(line)
            run.font.name = "Consolas"
            run.font.size = Pt(8)
    elif kind == "permissionTable":
        data = load_json(CONTENT / "data" / "permissions.json")
        codes = data.get("permissionCodes", [])
        labels = data.get("permissionLabels", {})
        modules = data.get("permissionModule", {})
        rows = [
            [code, labels.get(code, code), modules.get(code, "Other")]
            for code in codes
            if isinstance(code, str)
        ]
        docx_table(doc, ["Code", "Label", "Module"], rows)
    elif block.get("text"):
        add_runs(doc.add_paragraph(), block["text"])


def build_docx(articles, captions):
    doc = Document()
    for section in doc.sections:
        section.top_margin = Inches(0.8)
        section.bottom_margin = Inches(0.8)
        section.left_margin = Inches(0.9)
        section.right_margin = Inches(0.9)
        add_page_number(section.footer.paragraphs[0])

    normal = doc.styles["Normal"]
    normal.font.name = "Calibri"
    normal.font.size = Pt(10)
    normal.paragraph_format.space_after = Pt(6)

    title = doc.add_paragraph()
    title.alignment = WD_ALIGN_PARAGRAPH.CENTER
    run = title.add_run("SCHOOL MANAGEMENT SYSTEM")
    run.bold = True
    run.font.size = Pt(14)
    run.font.color.rgb = RGBColor(3, 156, 136)
    title = doc.add_paragraph()
    title.alignment = WD_ALIGN_PARAGRAPH.CENTER
    run = title.add_run(TITLE)
    run.bold = True
    run.font.size = Pt(28)
    title = doc.add_paragraph()
    title.alignment = WD_ALIGN_PARAGRAPH.CENTER
    run = title.add_run(SUBTITLE)
    run.font.size = Pt(12)
    for text in (EDITION, "Built from the JSON handbook and the School OS frontend."):
        paragraph = doc.add_paragraph()
        paragraph.alignment = WD_ALIGN_PARAGRAPH.CENTER
        paragraph.add_run(text).italic = True
    doc.add_page_break()

    doc.add_heading("Contents", level=1)
    for index, article in enumerate(articles, 1):
        doc.add_paragraph(f"{index}. {article.get('title', '')}")
    doc.add_page_break()

    doc.add_heading("What changed in this edition", level=1)
    doc.add_paragraph(
        "This edition reflects the current application, including the role-aware workspace, the school-owner-only "
        "delivery settings and the corrected score-sheet workflow."
    )
    for heading, body in WHATS_NEW:
        paragraph = doc.add_paragraph()
        paragraph.add_run(f"{heading}. ").bold = True
        paragraph.add_run(body)
    doc.add_page_break()

    for article in articles:
        doc.add_heading(article.get("title", "Untitled"), level=1)
        summary = article.get("summary")
        if summary:
            paragraph = doc.add_paragraph()
            run = paragraph.add_run(clean_inline(summary))
            run.italic = True
            run.font.color.rgb = RGBColor(75, 85, 99)
        for block in article.get("blocks", []) or []:
            render_block_docx(doc, block)
        doc.add_page_break()

    doc.add_heading("Screenshot gallery", level=1)
    doc.add_paragraph(
        "The images below are the genuine captures shipped with the handbook, taken in the Greenfield Academy demo "
        "workspace with the school owner account and a verified parent session."
    )
    for index, path in enumerate(sorted(SCREENSHOTS.glob("*.png")), 1):
        doc.add_picture(str(path), width=Inches(5.8))
        doc.paragraphs[-1].alignment = WD_ALIGN_PARAGRAPH.CENTER
        caption = captions.get(path.name, path.stem.replace("-", " ").title())
        paragraph = doc.add_paragraph()
        run = paragraph.add_run(f"Figure {index}. {caption}")
        run.italic = True
        run.font.size = Pt(9)
        paragraph.alignment = WD_ALIGN_PARAGRAPH.CENTER
        if index % 2 == 0:
            doc.add_page_break()

    doc.save(DOCX_OUT)
    print(f"Wrote {DOCX_OUT.name}")


# ---------------- HTML / PDF ----------------

def render_block_html(block) -> str:
    kind = block.get("type")
    parts: list[str] = []
    if kind in ("hero", "heading"):
        level = 2 if kind == "hero" else min(max(int(block.get("level", 2)), 2), 4)
        title = block.get("title") or block.get("text") or ""
        if title:
            parts.append(f"<h{level}>{inline_html(clean_inline(title))}</h{level}>")
        if kind == "hero" and block.get("text"):
            parts.append(f"<p>{inline_html(block['text'])}</p>")
        if block.get("actions"):
            parts.append("<ul>" + "".join(
                f"<li>{inline_html(action.get('label', ''))}</li>" for action in block["actions"]
            ) + "</ul>")
    elif kind in ("lead", "paragraph"):
        parts.append(f"<p>{inline_html(block.get('text', ''))}</p>")
    elif kind == "callout":
        parts.append(
            "<div class='callout'><strong>" + inline_html(clean_inline(block.get('title', 'Note')))
            + "</strong>" + "".join(f"<p>{inline_html(text)}</p>" for text in block.get('paragraphs', []) or [])
            + "</div>"
        )
    elif kind == "table":
        headers = "".join(f"<th>{inline_html(h)}</th>" for h in block.get('headers', []))
        rows = "".join(
            "<tr>" + "".join(f"<td>{inline_html(cell)}</td>" for cell in row) + "</tr>"
            for row in block.get('rows', [])
        )
        parts.append(f"<table><thead><tr>{headers}</tr></thead><tbody>{rows}</tbody></table>")
    elif kind in ("list", "steps", "checklist"):
        tag = "ol" if (block.get('ordered') or kind in ("steps", "checklist")) else "ul"
        items = []
        for item in block.get("items", []) or block.get("steps", []) or []:
            if isinstance(item, dict):
                label = clean_inline(item.get("title", ""))
                meta = clean_inline(item.get("meta", ""))
                text = f"{label} - {meta}" if meta else label
                if item.get("optional"):
                    text += " (optional)"
            else:
                text = clean_inline(str(item))
            items.append(f"<li>{inline_html(text)}</li>")
        parts.append(f"<{tag}>" + "".join(items) + f"</{tag}>")
    elif kind == "faq":
        for item in block.get("items", []) or []:
            parts.append(
                "<div class='faq'><strong>" + inline_html(item.get("summary", ""))
                + "</strong><p>" + inline_html(item.get("body", "")) + "</p></div>"
            )
    elif kind in ("cardGrid", "twoCol"):
        cards = "".join(
            "<div class='card'><strong>" + inline_html(card.get("title", ""))
            + "</strong><p>" + inline_html(card.get("body", "")) + "</p></div>"
            for card in block.get("cards", []) or []
        )
        parts.append(f"<div class='cards'>{cards}</div>")
    elif kind == "figure":
        src = block.get("src", "")
        path = DOC_ROOT / src
        if path.exists():
            image = f"<img src='{path.as_uri()}' alt='{html.escape(str(block.get('alt', '')))}'>"
        else:
            image = ""
        parts.append(
            "<figure>" + image + "<figcaption>" + inline_html(block.get("caption", "")) + "</figcaption></figure>"
        )
    elif kind == "code":
        parts.append("<pre>" + html.escape(str(block.get("text", ""))) + "</pre>")
    elif kind == "permissionTable":
        data = load_json(CONTENT / "data" / "permissions.json")
        codes = data.get("permissionCodes", [])
        labels = data.get("permissionLabels", {})
        modules = data.get("permissionModule", {})
        rows = "".join(
            f"<tr><td>{html.escape(code)}</td><td>{html.escape(labels.get(code, code))}</td>"
            f"<td>{html.escape(modules.get(code, 'Other'))}</td></tr>"
            for code in codes if isinstance(code, str)
        )
        parts.append(
            "<table><thead><tr><th>Code</th><th>Label</th><th>Module</th></tr></thead><tbody>"
            + rows + "</tbody></table>"
        )
    elif block.get("text"):
        parts.append(f"<p>{inline_html(block['text'])}</p>")
    return "".join(parts)


def build_html(articles, captions):
    body = [
        "<section class='cover'><p class='eyebrow'>SCHOOL MANAGEMENT SYSTEM</p>",
        f"<h1>{TITLE}</h1><p class='subtitle'>{SUBTITLE}</p>",
        f"<p class='meta'>{EDITION}</p><p class='meta'>Built from the JSON handbook and the School OS frontend.</p></section>",
        "<section class='page'><h2>Contents</h2><ol>",
    ]
    body += [f"<li>{html.escape(article.get('title', ''))}</li>" for article in articles]
    body.append("</ol></section>")
    body.append("<section class='page'><h2>What changed in this edition</h2>")
    body.append("<p>This edition reflects the current application.</p>")
    body += [f"<h3>{html.escape(heading)}</h3><p>{html.escape(text)}</p>" for heading, text in WHATS_NEW]
    body.append("</section>")
    for article in articles:
        body.append("<section class='page'>")
        body.append(f"<h2>{html.escape(article.get('title', 'Untitled'))}</h2>")
        if article.get("summary"):
            body.append(f"<p class='summary'>{inline_html(article['summary'])}</p>")
        body += [render_block_html(block) for block in article.get("blocks", []) or []]
        body.append("</section>")
    body.append("<section class='page'><h2>Screenshot gallery</h2>")
    body.append(
        "<p>Genuine captures from the Greenfield Academy demo workspace, using the school owner account and a "
        "verified parent session.</p>"
    )
    for index, path in enumerate(sorted(SCREENSHOTS.glob("*.png")), 1):
        caption = captions.get(path.name, path.stem.replace("-", " ").title())
        body.append(
            f"<figure><img src='{path.as_uri()}' alt='{html.escape(path.stem)}'>"
            f"<figcaption><strong>Figure {index}.</strong> {inline_html(caption)}</figcaption></figure>"
        )
    body.append("</section>")

    css = f"""
    @page {{ size: A4; margin: 16mm 14mm; }}
    body {{ font-family: 'Segoe UI', Arial, sans-serif; color: {INK}; font-size: 10pt; line-height: 1.45; }}
    .cover {{ text-align: center; padding-top: 70mm; page-break-after: always; }}
    .cover h1 {{ font-size: 34pt; color: {BRAND}; margin: 8mm 0; }}
    .eyebrow {{ letter-spacing: 2px; font-weight: bold; color: {BRAND}; }}
    .subtitle {{ font-size: 14pt; color: {MUTED}; }}
    .meta {{ font-size: 10pt; color: {MUTED}; font-style: italic; }}
    .page {{ page-break-before: always; }}
    h2 {{ color: {BRAND}; border-bottom: 1px solid {BRAND}; padding-bottom: 2mm; }}
    h3 {{ color: {INK}; margin-top: 6mm; }}
    .summary {{ color: {MUTED}; font-style: italic; }}
    .callout {{ border-left: 4px solid {BRAND}; background: #EFFAF8; padding: 3mm 5mm; margin: 4mm 0; }}
    .card {{ border: 1px solid #D1D5DB; border-radius: 4px; padding: 3mm 4mm; margin: 2mm 0; }}
    .cards {{ display: block; }}
    table {{ border-collapse: collapse; width: 100%; font-size: 8.5pt; margin: 4mm 0; }}
    th {{ background: #D9F2EE; text-align: left; }}
    th, td {{ border: 1px solid #B8C4C2; padding: 1.5mm 2mm; vertical-align: top; }}
    pre {{ background: #F3F4F6; padding: 3mm; white-space: pre-wrap; font-size: 8pt; }}
    figure {{ margin: 5mm 0; text-align: center; page-break-inside: avoid; }}
    figure img {{ max-width: 100%; max-height: 115mm; border: 1px solid #D1D5DB; }}
    figcaption {{ font-size: 8.5pt; color: {MUTED}; margin-top: 2mm; }}
    .xref {{ color: {BRAND}; }}
    """

    return (
        "<!doctype html><html><head><meta charset='utf-8'><title>"
        + html.escape(TITLE)
        + "</title><style>" + css + "</style></head><body>"
        + "".join(body)
        + "</body></html>"
    )


def chrome_path() -> str | None:
    candidates = [
        "C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe",
        "C:\\Program Files (x86)\\Google\\Chrome\\Application\\chrome.exe",
    ]
    for candidate in candidates:
        if Path(candidate).exists():
            return candidate
    return None


def build_pdf() -> None:
    chrome = chrome_path()
    if not chrome:
        raise SystemExit("Chrome not found; cannot build PDF")
    subprocess.run(
        [
            chrome,
            "--headless=new",
            "--disable-gpu",
            "--no-sandbox",
            "--no-pdf-header-footer",
            f"--print-to-pdf={PDF_OUT}",
            HTML_OUT.as_uri(),
        ],
        check=True,
        stdout=subprocess.DEVNULL,
        stderr=subprocess.DEVNULL,
    )
    print(f"Wrote {PDF_OUT.name}")


def main() -> None:
    articles = load_articles()
    captions = screenshot_captions()
    build_docx(articles, captions)
    HTML_OUT.write_text(build_html(articles, captions), encoding="utf-8")
    build_pdf()
    print(f"Guide sections: {len(articles)}; screenshots: {len(list(SCREENSHOTS.glob('*.png')))}")


if __name__ == "__main__":
    main()
