from playwright.sync_api import sync_playwright
import base64,subprocess,wave
with sync_playwright() as p:
    b=p.chromium.launch(executable_path="/usr/bin/google-chrome",args=["--no-sandbox"]);pg=b.new_page();e=[];pg.on("pageerror",lambda x:e.append(str(x)))
    pg.set_content("<script>"+open("song.js").read()+"</script>")
    print("bars ok:",pg.evaluate("[HOOK,VERSE,BRIDGE].every(s=>s.every(m=>m.reduce((a,x)=>a+x[1],0)===16))"))
    pg.set_default_timeout(280000);print("rendered secs, bars:",pg.evaluate("renderSong()"))
    w=wave.open("song.wav","wb");w.setnchannels(2);w.setsampwidth(2);w.setframerate(44100);i=0
    while True:
        s=pg.evaluate("i=>chunk(i,10)",i)
        if not s:break
        w.writeframes(base64.b64decode(s));i+=1
    w.close();print(e);b.close()
subprocess.run(["ffmpeg","-y","-loglevel","error","-i","song.wav","-af","loudnorm=I=-14:TP=-1:LRA=9,afade=t=out:st=133:d=5","-ar","44100","-b:a","192k","Hold the Yard - full version.mp3"],check=True)
