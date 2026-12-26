#!/usr/bin/env python3
import subprocess, time, sys, re
ADB="adb"
def sh(*a, timeout=120):
    r=subprocess.run([ADB]+list(a),capture_output=True,text=True,timeout=timeout)
    return r.stdout+r.stderr
def dump():
    sh("shell","uiautomator","dump","/sdcard/ui.xml")
    xml=sh("shell","cat","/sdcard/ui.xml")
    items=[]
    for m in re.finditer(r'text="([^"]*)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',xml):
        t=m.group(1).replace("&#10;"," ")
        if t: items.append((t,(int(m.group(2))+int(m.group(4)))//2,(int(m.group(3))+int(m.group(5)))//2))
    return items
def tap(sub):
    for t,x,y in sorted(dump(),key=lambda i:len(i[0])):
        if sub.lower() in t.lower():
            print("TAP",t,x,y,flush=True); sh("shell","input","tap",str(x),str(y)); return True
    print("NOTFOUND",sub,flush=True); return False
def swipe_up():
    sh("shell","input","swipe","540","1800","540","700","400"); time.sleep(2)
def swipe_down():
    sh("shell","input","swipe","540","700","540","1800","400"); time.sleep(2)
def wait_text(sub,detik=60):
    akhir=time.time()+detik
    while time.time()<akhir:
        if any(sub.lower() in t.lower() for t,_,_ in dump()): return True
        time.sleep(3)
    return False
hasil=open("hasil-emulator.txt","a")
def catat(s):
    print(s,flush=True); hasil.write(s+"\n"); hasil.flush()
def buat(jenis,nama,paket,minsdk=None):
    for _ in range(4): swipe_down()
    for _ in range(6):
        if tap("CREATE PROJECT"): break
        swipe_up()
    time.sleep(4)
    tap("CHOOSE APP TYPE"); time.sleep(3)
    tap(jenis); time.sleep(3)
    tap("Enter the app name"); time.sleep(2)
    sh("shell","input","text",nama); time.sleep(1)
    sh("shell","input","keyevent","4"); time.sleep(2)
    tap("Enter the package name"); time.sleep(2)
    sh("shell","input","text",paket); time.sleep(1)
    sh("shell","input","keyevent","4"); time.sleep(2)
    if minsdk:
        for _ in range(3):
            if tap("The lowest Android"): break
            swipe_up()
        time.sleep(2); sh("shell","input","text",minsdk); time.sleep(1)
        sh("shell","input","keyevent","4"); time.sleep(2)
    for _ in range(6):
        # tombol buat di bawah formulir
        items=[i for i in dump() if i[0].strip()=="CREATE PROJECT"]
        if items:
            _,x,y=items[0]; sh("shell","input","tap",str(x),str(y)); break
        swipe_up()
    ok=wait_text("Project created successfully",90)
    catat(("LULUS" if ok else "GAGAL")+" buat proyek "+nama)
    tap("LATER"); time.sleep(3)
    return ok
def build(nama):
    for _ in range(4): swipe_down()
    for _ in range(8):
        if tap("PROJECT "+nama.upper()): break
        swipe_up()
    time.sleep(6)
    # tombol Build di bar bawah editor (koordinat relatif pixel_4 1080x2280)
    sh("shell","input","tap","675","1980"); time.sleep(4)
    if not tap("Build on device"):
        catat("GAGAL build "+nama+": menu Build on device tidak ditemukan"); return
    akhir=time.time()+1500
    while time.time()<akhir:
        teks=" | ".join(t for t,_,_ in dump())
        if "APK ready" in teks:
            catat("LULUS build "+nama+": APK ready to install"); break
        if "Build failed" in teks:
            m=re.search(r"Failed: ([^|]+)",teks)
            catat("GAGAL build "+nama+": "+(m.group(1)[:300] if m else teks[:300])); break
        if "isn't responding" in teks: tap("Wait")
        time.sleep(15)
    else:
        catat("GAGAL build "+nama+": timeout 1500 detik")
    log=sh("shell","cat","/sdcard/Download/project/"+nama+"/bin/log-build.txt")
    open("log-build-"+nama+".txt","w").write(log)
    print(log[-2000:],flush=True)
    tap("CLOSE"); time.sleep(3)
    sh("shell","input","keyevent","4"); time.sleep(3)
def main():
    sh("shell","pm","grant","com.pembuataplikasi","android.permission.WRITE_EXTERNAL_STORAGE")
    sh("shell","pm","grant","com.pembuataplikasi","android.permission.READ_EXTERNAL_STORAGE")
    sh("shell","am","start","-n","com.pembuataplikasi/com.androlua.JavaHomeActivity")
    time.sleep(15)
    teks=" | ".join(t for t,_,_ in dump())
    catat(("LULUS" if "Version 1.0" in teks else "GAGAL")+" Beranda Plus Version 1.0")
    for jenis,nama,paket,minsdk in [
        ("Kotlin","UjiKotlin","com.uji.kotlin",None),
        ("Compose","UjiCompose","com.uji.compose",None),
        ("Python","UjiPython","com.uji.python","24"),
        ("HTML (WebView","UjiHtml","com.uji.html",None),
        ("Website","UjiSitus","com.uji.situs",None),
    ]:
        if buat(jenis,nama,paket,minsdk): build(nama)
    catat('INFO Hapus Data: diuji Master di HP, bukan di emulator')
if __name__=="__main__": main()
