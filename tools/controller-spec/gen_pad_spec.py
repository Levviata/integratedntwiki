#!/usr/bin/env python3
"""Exports controller_controls.xlsx (the Phase 7 specification) to the CSV snapshots the Java self-tests read.

    python3 tools/controller-spec/gen_pad_spec.py            # (re)writes the CSV files next to the workbook
    python3 tools/controller-spec/gen_pad_spec.py --check    # exits 1 when the CSV files are not what the workbook gives

The tests read the CSV files, not the workbook, so CI needs only a JDK. Every cell is written exactly as it is in the workbook
(UTF-8, symbols such as the PlayStation shapes included); nothing is normalised, so a change to the workbook shows up as a CSV diff
and as a test failure until the implementation follows it.
Needs: pip install openpyxl
"""
import csv, io, pathlib, sys

HERE = pathlib.Path(__file__).resolve().parent
BOOK = HERE / "controller_controls.xlsx"
SHEETS = {"Controller Controls": "controller_controls.csv", "Cross-Platform Mapping": "cross_platform_mapping.csv"}


def render(ws):
    out = io.StringIO(newline="")
    w = csv.writer(out, lineterminator="\n")
    for row in ws.iter_rows(values_only=True):
        w.writerow(["" if v is None else str(v) for v in row])
    return out.getvalue()


def main():
    import openpyxl
    wb = openpyxl.load_workbook(BOOK, data_only=True)
    missing = set(SHEETS) - set(wb.sheetnames)
    extra = set(wb.sheetnames) - set(SHEETS)
    if missing or extra:
        sys.exit(f"workbook sheets changed: missing {sorted(missing)}, new {sorted(extra)} - update SHEETS and the tests")
    bad = 0
    for sheet, name in SHEETS.items():
        text = render(wb[sheet])
        target = HERE / name
        if "--check" in sys.argv:
            if not target.exists() or target.read_text(encoding="utf-8") != text:
                print(f"OUT OF DATE: {name}")
                bad += 1
        else:
            target.write_text(text, encoding="utf-8", newline="")
            print(f"wrote {name} ({text.count(chr(10))} lines)")
    sys.exit(1 if bad else 0)


main()
