import json, struct, sys, time, zlib, os

out = sys.argv[1] if len(sys.argv) > 1 else "seed"
os.makedirs(out, exist_ok=True)

# 800x600 light-blue PNG with a dark bar (pure stdlib)
W, H = 800, 600
raw = b''
for y in range(H):
    raw += b'\x00'
    for x in range(W):
        if 100 < x < 700 and 250 < y < 350:
            raw += bytes([30, 50, 80])
        else:
            raw += bytes([200, 220, 235])

def chunk(t, d):
    c = t + d
    return struct.pack('>I', len(d)) + c + struct.pack('>I', zlib.crc32(c))

png = (b'\x89PNG\r\n\x1a\n'
       + chunk(b'IHDR', struct.pack('>IIBBBBB', W, H, 8, 2, 0, 0, 0))
       + chunk(b'IDAT', zlib.compress(raw)) + chunk(b'IEND', b''))
open(os.path.join(out, 'doc1.png'), 'wb').write(png)

# minimal valid 1-page PDF
objs = []
objs.append(b'1 0 obj<</Type/Catalog/Pages 2 0 R>>endobj\n')
objs.append(b'2 0 obj<</Type/Pages/Kids[3 0 R]/Count 1>>endobj\n')
objs.append(b'3 0 obj<</Type/Page/Parent 2 0 R/MediaBox[0 0 595 842]/Resources<</Font<</F1 4 0 R>>>>/Contents 5 0 R>>endobj\n')
objs.append(b'4 0 obj<</Type/Font/Subtype/Type1/BaseFont/Helvetica>>endobj\n')
stream = b'BT /F1 24 Tf 72 770 Td (Khazna CI test PDF) Tj ET'
objs.append(b'5 0 obj<</Length ' + str(len(stream)).encode() + b'>>stream\n' + stream + b'\nendstream endobj\n')
pdf = b'%PDF-1.4\n'
offs = []
for o in objs:
    offs.append(len(pdf))
    pdf += o
xref = len(pdf)
pdf += b'xref\n0 6\n0000000000 65535 f \n'
for o in offs:
    pdf += ('%010d 00000 n \n' % o).encode()
pdf += b'trailer<</Size 6/Root 1 0 R>>\nstartxref\n' + str(xref).encode() + b'\n%%EOF'
open(os.path.join(out, 'doc2.pdf'), 'wb').write(pdf)

now = int(time.time() * 1000)
docs = [
    {"id": "seed1", "title": "بطاقة التعريف الوطنية", "type": "هوية", "owner": "محمد", "file": "doc1.png", "mime": "image/png", "expiry": "2026-12-10", "added": now},
    {"id": "seed2", "title": "عقد العمل", "type": "هوية", "owner": "محمد", "file": "doc2.pdf", "mime": "application/pdf", "expiry": "2027-06-01", "added": now},
    {"id": "seed3", "title": "رخصة السياقة", "type": "هوية", "owner": "محمد", "file": "doc1.png", "mime": "image/png", "expiry": "2026-11-01", "added": now},
    {"id": "seed4", "title": "وصفة طبية", "type": "صحة", "owner": "", "file": "doc1.png", "mime": "image/png", "expiry": "", "added": now},
]
json.dump(docs, open(os.path.join(out, 'index.json'), 'w'), ensure_ascii=False)
print("seed written to", out)
