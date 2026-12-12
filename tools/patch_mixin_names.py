"""Dev-only: rewrite SRG ids (m_123_, f_123_) found inside class-file string constants to official names.
Used so third-party mixins that name SRG methods can run in the official-name dev environment."""
import gzip, re, struct, sys, zipfile, shutil, os
TSRG = sys.argv[1]; JAR = sys.argv[2]
names = {}
opener = gzip.open if TSRG.endswith('.gz') else open
for line in opener(TSRG, 'rt', encoding='utf-8'):
    if not line.startswith('\t') or line.startswith('\t\t'): continue
    parts = line.strip().split(' ')
    if len(parts) == 3: names[parts[2]] = parts[0]      # method: name desc srg
    elif len(parts) == 2: names[parts[1]] = parts[0]     # field: name srg
ID = re.compile(r'\b([mf]_\d+_)')
def patch(data):
    assert data[:4] == b'\xca\xfe\xba\xbe'
    count = struct.unpack('>H', data[8:10])[0]
    pos = 10; out = bytearray(data[:10]); i = 1; changed = False
    while i < count:
        tag = data[pos]
        if tag == 1:
            n = struct.unpack('>H', data[pos+1:pos+3])[0]; raw = data[pos+3:pos+3+n]
            try:
                s = raw.decode('utf-8'); t = ID.sub(lambda m: names.get(m.group(1), m.group(1)), s)
            except UnicodeDecodeError: t = None
            if t is not None and t != s:
                rb = t.encode('utf-8'); out += b'\x01' + struct.pack('>H', len(rb)) + rb; changed = True
            else: out += data[pos:pos+3+n]
            pos += 3 + n
        else:
            size = {3:5,4:5,5:9,6:9,7:3,8:3,9:5,10:5,11:5,12:5,15:4,16:3,17:5,18:5,19:3,20:3}[tag]
            out += data[pos:pos+size]; pos += size
            if tag in (5, 6): i += 1
        i += 1
    out += data[pos:]
    return bytes(out), changed
tmp = JAR + '.tmp'; patched = 0
with zipfile.ZipFile(JAR) as zi, zipfile.ZipFile(tmp, 'w', zipfile.ZIP_DEFLATED) as zo:
    for item in zi.infolist():
        data = zi.read(item.filename)
        if item.filename.endswith('.class') and 'mixin' in item.filename.lower():
            data, ch = patch(data); patched += ch
        zo.writestr(item, data)
shutil.move(tmp, JAR); print(os.path.basename(JAR), 'mixin classes patched:', patched)
