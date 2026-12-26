#!/usr/bin/env python3
"""Bangkitkan strings.xml per bahasa untuk label manifest dari TeksUI."""
import re, pathlib, xml.sax.saxutils as sax
ROOT = pathlib.Path.home()/"workspace/create-aplikasi-java"
JAVA = ROOT/"app/src/main/java/com/androlua"
RES = ROOT/"app/src/main/res"

def vals(path, name):
    s = path.read_text(encoding="utf-8")
    m = re.search(rf"String\[\] {name} = \{{(.*?)\n    \}};", s, re.S)
    raw = re.findall(r'"((?:[^"\\]|\\.)*)"', m.group(1))
    return [re.sub(r"\\(.)", lambda mm: {"n":"\n","t":"\t","r":"\r"}.get(mm.group(1), mm.group(1)), v) for v in raw]

K = vals(JAVA/"TeksUI.java", "KUNCI")
man_path = ROOT/"app/src/main/AndroidManifest.xml"
man = man_path.read_text(encoding="utf-8")
labels = sorted(set(l.replace("&amp;", "&") for l in re.findall(r'android:label="([^"]*)"', man)))
# label yang sudah @string dilewati; kumpulkan dari pemetaan lama bila ada

def slug(label):
    s = re.sub(r"[^a-z0-9]+", "_", label.lower()).strip("_")
    return "label_" + s

label_by_name = {}
for lab in labels:
    if lab.startswith("@string/"):
        continue
    label_by_name[slug(lab)] = lab
# bila manifest sudah memakai @string, baca strings.xml bawaan untuk daftarnya
base_strings = RES/"values/strings.xml"
if base_strings.exists():
    for name, val in re.findall(r'<string name="(label_[a-z0-9_]+)">(.*?)</string>',
                                base_strings.read_text(encoding="utf-8"), re.S):
        label_by_name.setdefault(name, sax.unescape(val))

codes = ["id","en","es","ar","zh","hi","pt","ru","ja","de","fr","ko","it","tr","vi","th","pl","uk","nl","fa","ur","bn","ta","te","mr","jv","su","ms","fil","sv","no","da","fi","el","cs","ro","hu","he","sw","am","ha","kk","uz","az","my","km","lo","ne","si","mn"]
qual = {"id": "values-in", "he": "values-iw"}
data = {c: vals(JAVA/f"TeksBahasa_{c}.java", "DATA") for c in codes}
missing = []
for code in codes:
    folder = RES/qual.get(code, f"values-{code}")
    folder.mkdir(parents=True, exist_ok=True)
    lines = ['<?xml version="1.0" encoding="utf-8"?>',
             "<!-- Dibangkitkan /tmp/gen_strings.py dari TeksUI: label manifest 50 bahasa. -->",
             "<resources>"]
    for name in sorted(label_by_name):
        lab = label_by_name[name]
        if lab == "Kausar APK Builder Plus":
            text = lab
        elif lab in K:
            text = data[code][K.index(lab)]
        else:
            if code == "id":
                missing.append(lab)
            text = lab
        esc = sax.escape(text).replace("'", "\\'").replace('"', '\\"')
        lines.append(f'    <string name="{name}">{esc}</string>')
    lines.append("</resources>")
    (folder/"strings.xml").write_text("\n".join(lines)+"\n", encoding="utf-8")

# manifest: label literal -> @string
def repl(m):
    lab = m.group(1).replace("&amp;", "&")
    return f'android:label="@string/{slug(lab)}"'
man2 = re.sub(r'android:label="([^"@][^"]*)"', repl, man)
man_path.write_text(man2, encoding="utf-8")
print("strings.xml:", len(codes), "bahasa,", len(label_by_name), "label")
print("belum ada kunci TeksUI:", missing)
