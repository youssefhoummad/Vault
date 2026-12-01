import sys, re
arg = sys.argv[1]
idx = 0
if '#' in arg:
    arg, n = arg.rsplit('#', 1)
    idx = int(n)
label_re = arg
import xml.etree.ElementTree as ET
try:
    tree = ET.parse('/tmp/ui.xml')
except Exception as e:
    print("parse error", e, file=sys.stderr); sys.exit(1)
hits = []
for node in tree.iter('node'):
    t = node.get('text') or ''
    d = node.get('content-desc') or ''
    if (t and re.search(label_re, t)) or (d and re.search(label_re, d)):
        m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', node.get('bounds') or '')
        if m:
            x1, y1, x2, y2 = map(int, m.groups())
            hits.append(((x1 + x2) // 2, (y1 + y2) // 2))
if hits:
    print(*hits[idx if idx < len(hits) else -1])
    sys.exit(0)
sys.exit(1)
