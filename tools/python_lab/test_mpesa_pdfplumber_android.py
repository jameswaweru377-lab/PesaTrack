"""No private/customer PDFs: synthetic tables exercising the embedded engine."""
import io
import base64
import json
import unittest
from datetime import datetime
from decimal import Decimal
from unittest.mock import patch
from pdfminer.pdfdocument import PDFPasswordIncorrect

from reportlab.pdfgen import canvas
from reportlab.lib.pdfencrypt import StandardEncryption
from mpesa_pdf_engine import extract_bytes
from mpesa_wallet_reconcile import reconcile


def draw_pdf(wrong_total=False, encrypted=False):
    output = io.BytesIO()
    c = canvas.Canvas(output, pagesize=(1000, 700),
                     encrypt=StandardEncryption(userPassword="invented-opening-pass", ownerPassword="invented-owner-pass")
                     if encrypted else None)
    def table(xs, top, header, body, row_height=37):
        ys = [700-top-i*row_height for i in range(len(body)+2)]
        for x in xs:
            c.line(x,ys[0],x,ys[-1])
        for y in ys:
            c.line(xs[0],y,xs[-1],y)
        for row_no, row in enumerate([header]+body):
            for i, value in enumerate(row):
                lines = str(value).split("\n")
                for index, text in enumerate(lines):
                    c.setFont("Helvetica", 10)
                    c.drawString(xs[i]+5, ys[row_no]-13-index*11, text)
    table([45,300,425,565],45,
          ["Transaction\nType","Paid In","Paid Out"],
          [["Received Money","300.00","0.00"],
           ["Overdraft","100.00","0.00"],
           ["Send Money","0.00","300.00"],
           ["Pay Bill","0.00","100.00"],
           ["TOTAL","400.00" if not wrong_total else "500.00","400.00"]],
          27)
    table([45,145,300,545,668,754,843,965],245,
          ["Receipt\nNo.","Completion\nTime","Details","Transaction\nStatus","Paid\nIn","Withdrawn","Balance"],
          [["QAB1234569","2026-04-26\n07:03:19","Send Money Reversal via API","Completed","-","-300.00","0.00"],
           ["QAB1234568","2026-04-25\n22:48:09","Fuliza Paybill payment","Completed","-","-100.00","0.00"],
           ["QAB1234568","2026-04-25\n22:48:09","OverDraft of Credit Party","Completed","100.00","-","100.00"],
           ["QAB1234567","2026-04-25\n22:40:16","Loan Payments","Completed","300.00","-","300.00"]],
          43)
    c.showPage();c.save()
    return output.getvalue()


def draw_long_pdf(ending=None, repeat_headings=True, drop_last_page=False):
    """Two invented pages of four payments each, then an optional page with only text."""
    output = io.BytesIO()
    c = canvas.Canvas(output, pagesize=(1000, 700))

    def table(xs, top, body, height):
        ys = [700-top-i*height for i in range(len(body)+1)]
        for x in xs:
            c.line(x, ys[0], x, ys[-1])
        for y, row in zip(ys, body + [[]]):
            c.line(xs[0], y, xs[-1], y)
            for x, value in zip(xs, row):
                c.drawString(x+5, y-15, value)

    c.setFont("Helvetica", 9)
    table([45, 300, 425, 565], 45,
          [["Transaction Type", "Paid In", "Paid Out"], ["Received", "0.00", "0.00"], ["Sent", "0.00", "80.00"],
           ["Pay Bill", "0.00", "0.00"], ["TOTAL", "0.00", "80.00"]], 27)
    headings = ["Receipt No.", "Completion Time", "Details", "Transaction Status", "Paid In", "Withdrawn", "Balance"]
    for page in range(1 if drop_last_page else 2):
        rows = [[f"QAB000000{8-n}", f"2026-12-01 1{8-n}:00:00", "Merchant Payment", "Completed", "-", "-10.00",
                 f"{20+10*n}.00"] for n in range(page*4, page*4+4)]
        table([45, 145, 300, 545, 668, 754, 843, 965], 245,
              ([headings] if page == 0 or repeat_headings else []) + rows, 43)
        c.showPage()
        c.setFont("Helvetica", 9)
    if ending:
        c.drawString(45, 600, ending)
        c.showPage()
    c.save()
    return output.getvalue()


class OfflineMpesaPdfTest(unittest.TestCase):
    def test_real_encrypted_pdf_requires_password_then_opens_with_correct_password(self):
        from mpesa_pdf_engine import inspect_pdf

        encoded = base64.b64encode(draw_pdf(encrypted=True)).decode("ascii")
        locked = json.loads(inspect_pdf(encoded, ""))
        self.assertEqual("pdf_password_rejected", locked["reason"])
        wrong = json.loads(inspect_pdf(encoded, "invented-wrong-password"))
        self.assertEqual("pdf_password_rejected", wrong["reason"])
        unlocked = json.loads(inspect_pdf(encoded, "invented-opening-pass"))
        self.assertEqual("ready_for_separate_activity_review", unlocked["status"], unlocked.get("reason"))

    def test_password_rejected_has_safe_specific_reason_for_retry(self):
        from mpesa_pdf_engine import inspect_pdf

        encoded = base64.b64encode(draw_pdf()).decode("ascii")
        with patch("pdfplumber.open", side_effect=PDFPasswordIncorrect("PRIVATE_PASSWORD_DETAILS")):
            result = json.loads(inspect_pdf(encoded, ""))

        self.assertEqual("blocked", result["status"])
        self.assertEqual("pdf_password_rejected", result["reason"])
        self.assertNotIn("PRIVATE_PASSWORD_DETAILS", json.dumps(result))

    def test_other_pdf_open_failure_does_not_request_a_password(self):
        from mpesa_pdf_engine import inspect_pdf

        encoded = base64.b64encode(draw_pdf()).decode("ascii")
        with patch("pdfplumber.open", side_effect=RuntimeError("PRIVATE_DOCUMENT_DETAILS")):
            result = json.loads(inspect_pdf(encoded, ""))

        self.assertEqual("blocked", result["status"])
        self.assertNotEqual("pdf_password_rejected", result["reason"])
        self.assertNotIn("PRIVATE_DOCUMENT_DETAILS", json.dumps(result))

    def test_physical_table_cells_are_extracted_once(self):
        import mpesa_pdf_engine

        original = mpesa_pdf_engine._cell
        calls = 0

        def counted(page, rect):
            nonlocal calls
            calls += 1
            return original(page, rect)

        with patch.object(mpesa_pdf_engine, "_cell", counted):
            result = extract_bytes(draw_pdf())

        self.assertEqual("ready_for_separate_activity_review", result["status"])
        # Only the summary table uses per-cell crops; the physical table uses one
        # page-wide character assignment and retains the exact ownership checks.
        self.assertEqual(18, calls)

    def test_review_deadline_fails_closed(self):
        import mpesa_pdf_engine

        with patch.object(mpesa_pdf_engine, "MAX_REVIEW_SECONDS", 0):
            with self.assertRaisesRegex(ValueError, "local_review_timeout"):
                extract_bytes(draw_pdf())
    def test_unusual_grid_text_uses_crop_fallback(self):
        import mpesa_pdf_engine

        original = mpesa_pdf_engine._extract_table_grid_once

        def altered_header(page, rectangles):
            result = original(page, rectangles)
            if result is not None and result[0]:
                result[0][0][0] = "UNEXPECTED"
            return result

        with patch.object(mpesa_pdf_engine, "_extract_table_grid_once", altered_header):
            result = extract_bytes(draw_pdf())

        self.assertEqual("ready_for_separate_activity_review", result["status"])
        self.assertEqual(4, len(result["lines"]))

    def test_crop_fallback_checks_deadline_between_cells(self):
        import mpesa_pdf_engine

        original_grid = mpesa_pdf_engine._extract_table_grid_once
        original_cell = mpesa_pdf_engine._cell
        now = [0.0]
        calls = 0

        def altered_header(page, rectangles):
            result = original_grid(page, rectangles)
            if result is not None and result[0]:
                result[0][0][0] = "UNEXPECTED"
            return result

        def expire_after_first_fallback_cell(page, rect):
            nonlocal calls
            calls += 1
            value = original_cell(page, rect)
            if calls == 19:  # 18 summary cells, then one detailed-table cell
                now[0] = mpesa_pdf_engine.MAX_REVIEW_SECONDS + 1
            return value

        with patch.object(mpesa_pdf_engine.time, "monotonic", lambda: now[0]), \
                patch.object(mpesa_pdf_engine, "_extract_table_grid_once", altered_header), \
                patch.object(mpesa_pdf_engine, "_cell", expire_after_first_fallback_cell):
            with self.assertRaisesRegex(ValueError, "local_review_timeout"):
                extract_bytes(draw_pdf())

        self.assertEqual(19, calls)

    def test_physical_table_and_fuliza_review(self):
        result=extract_bytes(draw_pdf())
        self.assertEqual("ready_for_separate_activity_review",result["status"])
        self.assertEqual(4,len(result["lines"]))
        self.assertEqual(4,result["report"]["financialRows"])
        self.assertEqual(1,result["report"]["fuliza_separately_checked"])
        self.assertEqual(40000,result["report"]["paidInMinor"])
        self.assertEqual(40000,result["report"]["paidOutMinor"])
        self.assertFalse(result["report"]["verified_for_sms_ledger_import"])

    def test_official_summary_mismatch_rejected(self):
        with self.assertRaisesRegex(ValueError,"detailed_totals_mismatch"):
            extract_bytes(draw_pdf(True))

    def test_non_fuliza_zero_sum_cannot_bypass(self):
        t=datetime(2026,4,26,7)
        from datetime import timedelta
        def row(receipt,minute,delta,balance,description):
            return {"receipt":receipt,"when":t-timedelta(minutes=minute),
                    "delta":Decimal(delta),"balance":Decimal(balance),
                    "description":description,"page":1,"row":minute+1}
        rows=[row("R1",0,"-300","0","Reversal"),
              row("R2",10,"-100","0","ordinary payment"),
              row("R2",10,"100","100","OverDraft of Credit Party"),
              row("R3",20,"300","300","Loan payment")]
        with self.assertRaises(ValueError):
            reconcile(rows)

    def test_same_receipt_distinct_legs_preserved(self):
        result=extract_bytes(draw_pdf())
        self.assertEqual("QAB1234568",result["lines"][1]["reference"])
        self.assertEqual("QAB1234568",result["lines"][2]["reference"])
        self.assertEqual(-10000,-result["lines"][1]["withdrawnMinor"])
        self.assertEqual(10000,result["lines"][2]["paidInMinor"])

    def test_closing_note_page_without_payments_is_allowed(self):
        result = extract_bytes(draw_long_pdf(ending="Disclaimer: invented closing note"))
        self.assertEqual(8, len(result["lines"]))

    def test_last_page_that_names_a_receipt_outside_the_table_is_refused(self):
        with self.assertRaisesRegex(ValueError, "physical_seven_column_table_not_unique"):
            extract_bytes(draw_long_pdf(ending="QAB0000099 invented payment outside a table"))

    def test_headings_may_be_printed_on_the_first_page_only(self):
        self.assertEqual(8, len(extract_bytes(draw_long_pdf(repeat_headings=False))["lines"]))

    def test_rows_missing_from_a_page_are_refused(self):
        with self.assertRaisesRegex(ValueError, "detailed_totals_mismatch"):
            extract_bytes(draw_long_pdf(ending="Disclaimer", drop_last_page=True))

    def test_every_refusal_code_reaches_the_phone(self):
        import inspect as source
        import re
        import mpesa_pdf_engine
        import mpesa_wallet_reconcile

        allowed = source.getsource(mpesa_pdf_engine.inspect_pdf)
        for code in re.findall(r"ValueError\(['\"](\w+)['\"]\)",
                               source.getsource(mpesa_pdf_engine) + source.getsource(mpesa_wallet_reconcile)):
            self.assertIn(code, allowed)


def wallet(moves, start="1000"):
    """Oldest first: (description, amount, printed balance or None, same receipt as before)."""
    from datetime import timedelta
    balance, number, rows = Decimal(start), 0, []
    for description, amount, printed, same in moves:
        number += not same
        balance += Decimal(amount)
        rows.append({"receipt": f"R{number}", "when": datetime(2026, 12, 1) + timedelta(minutes=number),
                     "delta": Decimal(amount), "balance": balance if printed is None else Decimal(printed),
                     "description": description})
    return rows[::-1]


class WalletProofTest(unittest.TestCase):
    BUY = ("Merchant Payment", "-50", None, False)

    def fuliza(self, how):
        return [("OverDraft of Credit Party", "100", "100", False), (how, "-100", "0", True)]

    def test_any_kind_of_fuliza_spending_is_checked_beside_the_wallet(self):
        for how in ("Merchant Payment Fuliza M-Pesa", "Customer Transfer Fuliza MPesa"):
            self.assertEqual(1, reconcile(wallet([self.BUY, *self.fuliza(how), self.BUY]))["fuliza_separately_checked"])

    def test_fuliza_twice_in_a_row_and_at_either_end(self):
        pair = self.fuliza("Fuliza Merchant Payment")
        for moves in ([self.BUY, *pair, *pair, self.BUY], [self.BUY, *pair], [*pair, self.BUY]):
            result = reconcile(wallet(moves))
            self.assertEqual(len(moves) - moves.count(self.BUY), 2 * result["fuliza_separately_checked"])
            self.assertEqual(100000, result["derived_opening_minor"])

    def test_fuliza_cannot_hide_a_break_in_the_wallet(self):
        with self.assertRaises(ValueError):
            reconcile(wallet([self.BUY, *self.fuliza("Fuliza Merchant Payment"),
                              ("Merchant Payment", "-50", "700", False), self.BUY]))

    def test_zero_lines_follow_their_balance_not_their_name(self):
        zero = ("KCB M-PESA Loan Request", "0", None, False)
        for moves in ([self.BUY, zero, self.BUY], [self.BUY, zero], [zero, self.BUY]):
            self.assertEqual(1, reconcile(wallet(moves))["source_informational_rows"])
        for moves in ([self.BUY, (zero[0], "0", "1", False), self.BUY], [self.BUY, (zero[0], "0", "1", False)]):
            with self.assertRaisesRegex(ValueError, "informational_balance_mismatch"):
                reconcile(wallet(moves))


if __name__=="__main__":
    unittest.main()
