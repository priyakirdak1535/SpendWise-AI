"""Monthly PDF report from AGGREGATES only (no merchants, no raw transactions). Uses ReportLab.
Note: the built-in PDF fonts lack the rupee glyph, so amounts are written as 'Rs'."""
from io import BytesIO
from xml.sax.saxutils import escape

from reportlab.lib import colors
from reportlab.lib.pagesizes import A4
from reportlab.lib.styles import ParagraphStyle, getSampleStyleSheet
from reportlab.lib.units import mm
from reportlab.graphics.shapes import Drawing, Rect, String
from reportlab.platypus import Paragraph, SimpleDocTemplate, Spacer, Table, TableStyle

from budget_engine.engine import BUDGET_DISCLAIMER, LABEL_AVAILABLE, LABEL_REMAINING


def _rs(x) -> str:
    return "Rs {:,.2f}".format(float(x))


def build_monthly_pdf(month: str, income, fixed, savings, total_spent, category_totals: dict,
                      forecast: dict = None, data_origin_note: str = "Detected and manually entered transactions") -> bytes:
    available = float(income) - float(fixed) - float(savings)
    remaining = available - float(total_spent)
    ss = getSampleStyleSheet()
    small = ParagraphStyle("small", parent=ss["Normal"], fontSize=8, textColor=colors.HexColor("#555555"))
    buf = BytesIO()
    doc = SimpleDocTemplate(buf, pagesize=A4, title=f"SpendWise report {month}", author="SpendWise AI",
                            leftMargin=18 * mm, rightMargin=18 * mm, topMargin=16 * mm, bottomMargin=16 * mm)
    el = [Paragraph(f"SpendWise AI - Monthly Report {escape(month)}", ss["Title"]),
          Paragraph(escape(data_origin_note), small), Spacer(1, 8)]

    rows = [["Item", "Amount"], ["Monthly income", _rs(income)], ["Fixed expenses", _rs(fixed)],
            ["Savings target", _rs(savings)], [LABEL_AVAILABLE, _rs(available)],
            ["Total spending", _rs(total_spent)], [LABEL_REMAINING, _rs(remaining)]]
    t = Table(rows, colWidths=[90 * mm, 60 * mm])
    t.setStyle(TableStyle([("BACKGROUND", (0, 0), (-1, 0), colors.HexColor("#0B1020")),
                           ("TEXTCOLOR", (0, 0), (-1, 0), colors.white), ("ALIGN", (1, 0), (1, -1), "RIGHT"),
                           ("GRID", (0, 0), (-1, -1), 0.25, colors.grey), ("FONTSIZE", (0, 0), (-1, -1), 9)]))
    el += [Paragraph("Budget performance", ss["Heading2"]), t, Spacer(1, 10)]

    cats = sorted(((k, float(v)) for k, v in category_totals.items()), key=lambda kv: -kv[1])
    el.append(Paragraph("Category-wise spending", ss["Heading2"]))
    if cats:
        top = cats[0][1] or 1
        d = Drawing(170 * mm, 7 * mm * len(cats) + 4)
        for i, (name, val) in enumerate(cats):
            y = (len(cats) - 1 - i) * 7 * mm + 2
            d.add(String(0, y + 1, name[:22], fontSize=8))
            d.add(Rect(45 * mm, y, max(val / top * 80 * mm, 0.5), 4 * mm, fillColor=colors.HexColor("#7C4DFF"), strokeColor=None))
            d.add(String(128 * mm, y + 1, _rs(val), fontSize=8))
        el.append(d)
    else:
        el.append(Paragraph("No category data for this month.", ss["Normal"]))

    el.append(Paragraph("Forecast", ss["Heading2"]))
    if forecast and forecast.get("projected_total") is not None:
        el.append(Paragraph(f"Projected month total: {_rs(forecast['projected_total'])} "
                            f"(range {_rs(forecast['low'])} - {_rs(forecast['high'])}). Heuristic estimate, not a guarantee.", ss["Normal"]))
    else:
        el.append(Paragraph("Not enough data for a forecast.", ss["Normal"]))
    el += [Spacer(1, 14), Paragraph(escape(BUDGET_DISCLAIMER), small)]
    doc.build(el)
    return buf.getvalue()
