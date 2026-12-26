#!/usr/bin/env python3
from io import BytesIO
from pathlib import Path
from xml.etree import ElementTree
from zipfile import ZipFile

from docx import Document
from openpyxl import Workbook
from pptx import Presentation

fixtures = Path(__file__).resolve().parent.parent / "fixtures"
fixtures.mkdir(parents=True, exist_ok=True)

# DOCX
_doc = Document()
_doc.add_heading("kkFileView E2E", level=1)
_doc.add_paragraph("This is a DOCX fixture for Phase-2 E2E.")
_doc.save(fixtures / "sample.docx")

# XLSX
_wb = Workbook()
_ws = _wb.active
_ws.title = "Sheet1"
_ws["A1"] = "name"
_ws["B1"] = "value"
_ws["A2"] = "kkFileView"
_ws["B2"] = 2
_wb.save(fixtures / "sample.xlsx")

# Excel can use a localized built-in format without declaring it in numFmts.
# openpyxl does not write cached formula results, so add the value to the XML.
formats = Workbook()
sheet = formats.active
sheet["A1"] = 45455
sheet["B1"] = "=A1"
sheet["B1"].number_format = "0.00"
sheet["C1"] = 46219
sheet["C1"].number_format = 'm"月"d"日"'
source = BytesIO()
formats.save(source)
ns = "{http://schemas.openxmlformats.org/spreadsheetml/2006/main}"
ElementTree.register_namespace("", ns[1:-1])
with ZipFile(source) as original, ZipFile(fixtures / "number-formats.xlsx", "w") as output:
    for entry in original.infolist():
        content = original.read(entry)
        if entry.filename == "xl/styles.xml":
            styles = ElementTree.fromstring(content)
            styles.find(f"{ns}cellXfs/{ns}xf[@numFmtId='2']").set("numFmtId", "31")
            content = ElementTree.tostring(styles, encoding="utf-8")
        if entry.filename == "xl/worksheets/sheet1.xml":
            cells = ElementTree.fromstring(content)
            cells.find(f".//{ns}c[@r='B1']/{ns}v").text = "45455"
            content = ElementTree.tostring(cells, encoding="utf-8")
        output.writestr(entry, content)

# PPTX
_prs = Presentation()
slide_layout = _prs.slide_layouts[1]
slide = _prs.slides.add_slide(slide_layout)
slide.shapes.title.text = "kkFileView E2E"
slide.placeholders[1].text = "This is a PPTX fixture for Phase-2 E2E."
_prs.save(fixtures / "sample.pptx")

print("office fixtures generated in", fixtures)
