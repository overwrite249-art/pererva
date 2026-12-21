# Generates the widget animation frames (app/src/main/res/drawable/fx_*.xml). Run: python3 tools/gen_widget_fx.py

import os, math
import pathlib
R=str(pathlib.Path(__file__).resolve().parent.parent/'app/src/main/res/drawable')+'/'
INK='#FF15151A'
BELL="M12,22c1.1,0 2,-0.9 2,-2h-4c0,1.1 0.89,2 2,2zM18,16v-5c0,-3.07 -1.64,-5.64 -4.5,-6.32L13.5,4c0,-0.83 -0.67,-1.5 -1.5,-1.5s-1.5,0.67 -1.5,1.5v0.68C7.63,5.36 6,7.92 6,11v5l-2,2v1h16v-1l-2,-2z"
def bell(name, angle, waves=0.0):
    w=''
    if waves>0:
        a=int(255*waves)
        for d in ('M3.2,8.2 Q1.4,12 3.2,15.8','M20.8,8.2 Q22.6,12 20.8,15.8','M5.6,9.6 Q4.6,12 5.6,14.4','M18.4,9.6 Q19.4,12 18.4,14.4'):
            w+=f'    <path android:pathData="{d}" android:strokeColor="{INK}" android:strokeWidth="1.3" android:strokeLineCap="round" android:strokeAlpha="{waves:.2f}" android:fillColor="#00000000"/>\n'
    s=f'''<?xml version="1.0" encoding="utf-8"?>
<!-- generated: widget bell frame (Material "notifications" glyph, Apache 2.0) -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="48dp" android:height="48dp" android:viewportWidth="24" android:viewportHeight="24">
{w}    <group android:pivotX="12" android:pivotY="12" android:scaleX="0.72" android:scaleY="0.72">
        <group android:pivotX="12" android:pivotY="2.5" android:rotation="{angle}">
            <path android:fillColor="{INK}" android:pathData="{BELL}"/>
        </group>
    </group>
</vector>
'''
    open(R+name+'.xml','w').write(s)
frames={}
def F(angle,waves=0.0):
    key=f'fx_bell_a{"m" if angle<0 else ""}{abs(angle)}_w{int(waves*100)}'
    if key not in frames:
        bell(key,angle,waves); frames[key]=1
    return key
def alist(name, items, comment):
    s='<?xml version="1.0" encoding="utf-8"?>\n<!-- '+comment+' -->\n<animation-list xmlns:android="http://schemas.android.com/apk/res/android" android:oneshot="false">\n'
    for d,ms in items: s+=f'    <item android:drawable="@drawable/{d}" android:duration="{ms}"/>\n'
    s+='</animation-list>\n'
    open(R+name+'.xml','w').write(s)
wig=[14,-12,10,-8,6,-4,2,0]
def ring(amp=1.0, waves=0.0, step=40):
    return [(F(int(round(a*amp)), waves if i%2==0 else waves*0.4), step) for i,a in enumerate(wig)]
# > 30 min: one small nudge every ~4 s
alist('fx_bell_calm', [(F(0),3800)] + ring(0.5, 0, 60), 'bell, > 30 min left: a lazy nudge every 4 s')
# 20-30 min: every 2.5 s
alist('fx_bell_easy', [(F(0),2400)] + ring(0.8, 0, 50), 'bell, 20-30 min left: a ring every 2.5 s')
# 10-20 min: every 1.2 s
alist('fx_bell_soon', [(F(0),1100)] + ring(1.0, 0.5, 45), 'bell, 10-20 min left: rings every 1.2 s')
# < 10 min: non-stop ringing with sound waves
alist('fx_bell_now', ring(1.3, 1.0, 35) + ring(1.1, 1.0, 35), 'bell, < 10 min left: rings non-stop')

# sparkles over whole card (703x395 frame)
def star(cx,cy,r):
    q=r*0.28
    return f'M{cx},{cy-r} Q{cx+q*0.35},{cy-q*0.35} {cx+r},{cy} Q{cx+q*0.35},{cy+q*0.35} {cx},{cy+r} Q{cx-q*0.35},{cy+q*0.35} {cx-r},{cy} Q{cx-q*0.35},{cy-q*0.35} {cx},{cy-r}Z'
def sparkle_set(prefix, pts, n=16, color='#FFFFFFFF', comment=''):
    items=[]
    for f in range(n):
        paths=''
        for i,(x,y,r) in enumerate(pts):
            ph=(f/n + i/len(pts)*0.62)%1.0
            v=max(0.0, math.sin(ph*math.pi*2))  # on half of the cycle
            if v<0.05: continue
            rr=round(r*(0.35+0.65*v),1)
            paths+=f'    <path android:fillColor="{color}" android:fillAlpha="{0.25+0.75*v:.2f}" android:pathData="{star(x,y,rr)}"/>\n'
        name=f'{prefix}_f{f}'
        open(R+name+'.xml','w').write(f'''<?xml version="1.0" encoding="utf-8"?>
<!-- generated: widget sparkle frame {f}, in the 703x395 card frame -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="703dp" android:height="395dp" android:viewportWidth="703" android:viewportHeight="395">
{paths if paths else '    <path android:fillColor="#00000000" android:pathData="M0,0h1v1h-1z"/>'+chr(10)}</vector>
''')
        items.append((name,110))
    alist(prefix, items, comment)
# break: cool owl in shades (x~270-570, y~190-395) - twinkles around him
sparkle_set('fx_break', [(300,215,16),(585,238,13),(545,330,11),(262,318,10),(640,170,9),(214,252,8)], comment='break: sparkles twinkle around the cool owl')
# no lessons: flying owl on the right, little stars trail behind him
sparkle_set('fx_free', [(395,48,11),(472,24,7),(358,318,9),(404,368,7),(640,24,8),(318,268,6)], comment='no lessons: stars trail the flying owl')
print(len(frames),'bell frames')
