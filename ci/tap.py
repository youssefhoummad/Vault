import sys, re
label_re = sys.argv[1]
import xml.etree.ElementTree as ET
try:
    tree = ET.parse('/tmp/ui.xml')
except Exception as e:
    print("parse error", e, file=sys.stderr); sys.exit(1)
for node in tree.iter('node'):
    t = node.get('text') or ''
    if t and re.search(label_re, t):
        m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', node.get('bounds') or '')
        if m:
            x1, y1, x2, y2 = map(int, m.groups())
            print((x1 + x2) // 2, (y1 + y2) // 2)
            sys.exit(0)
sys.exit(1)
