"""Generate a small, valid multi-page PDF for on-device smoke testing.

Pure standard library — writes correct xref offsets so the file opens in
any PDF reader (PDFium included). Each page contains a known phrase so the
app's text search can be exercised.
"""
import sys
from pathlib import Path


def build_pdf(out_path: str, pages: int = 3) -> None:
    objects = []
    # Catalog + Pages tree
    objects.append(b"<< /Type /Catalog /Pages 2 0 R >>")
    kids = " ".join(f"{3 + i * 2} 0 R" for i in range(pages))
    objects.append(
        b"<< /Type /Pages /Kids [%s] /Count %d >>" % (kids.encode(), pages)
    )
    # Font is appended last, so its object number is known up front:
    # 1 (catalog) + 1 (pages) + 2 per page + 1 (this font) = 2*pages + 3
    font_id = 2 * pages + 3
    for i in range(pages):
        page_id = 3 + i * 2
        content_id = page_id + 1
        objects.append(
            (
                b"<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] "
                b"/Resources << /Font << /F1 %d 0 R >> >> /Contents %d 0 R >>"
            )
            % (font_id, content_id)
        )
        phrase = f"SMOKE TEST PAGE {i + 1} of the PDF All Rounder"
        content = (
            b"BT /F1 24 Tf 72 720 Td (%s) Tj ET\n"
            b"BT /F1 14 Tf 72 680 Td (Search me: unique phrase page%d) Tj ET\n"
            % (phrase.encode(), i + 1)
        )
        objects.append(b"<< /Length %d >>\nstream\n%s\nendstream" % (len(content), content))

    # Font
    font = b"<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>"
    objects.append(font)

    data = b"%PDF-1.4\n"
    offsets = [0]
    for obj in objects:
        offsets.append(len(data))
        idx = len(offsets) - 1
        data += b"%d 0 obj\n" % idx
        data += obj + b"\nendobj\n"

    xref_pos = len(data)
    data += b"xref\n0 %d\n" % (len(objects) + 1)
    data += b"0000000000 65535 f \n"
    for off in offsets[1:]:
        data += b"%010d 00000 n \n" % off
    data += (
        b"trailer\n<< /Size %d /Root 1 0 R >>\nstartxref\n%d\n%%%%EOF\n"
        % (len(objects) + 1, xref_pos)
    )

    output_path = Path(out_path)
    output_path.parent.mkdir(parents=True, exist_ok=True)
    with output_path.open("wb") as f:
        f.write(data)
    print(f"Wrote {out_path}: {len(data)} bytes, {pages} pages")


if __name__ == "__main__":
    build_pdf(sys.argv[1] if len(sys.argv) > 1 else "TEST DATA/sample_smoke.pdf")
