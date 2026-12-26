"""Check compiled Bukkit references against released Spigot API JARs.
Run after mvn package. The optional argument is an API cache directory.
This checks linkage, not server behavior, permissions or packet translation.
"""
from pathlib import Path
import struct
import sys
import urllib.request
import xml.etree.ElementTree as ET
import zipfile

ROOT = Path(__file__).resolve().parents[1]
CACHE = Path(sys.argv[1]) if len(sys.argv)>1 else ROOT / "target/apis"
VERSIONS = ["1.21"] + ["1.21."+str(i) for i in range(1,12)] + [
    "26.1","26.1.1","26.1.2","26.2","26.3","26.4","26.4.1"]

def fetch(v):
    CACHE.mkdir(exist_ok=True,parents=True)
    file=CACHE/(v+".jar")
    if not file.exists():
        url="https://hub.spigotmc.org/nexus/content/repositories/snapshots/org/spigotmc/spigot-api/"+v+"-R0.1-SNAPSHOT/"
        xml=ET.fromstring(urllib.request.urlopen(url+"maven-metadata.xml").read())
        build=next(i.findtext("value") for i in xml.findall(".//snapshotVersion")
                   if i.findtext("extension")=="jar" and not i.findtext("classifier"))
        urllib.request.urlretrieve(url+"spigot-api-"+build+".jar",file)
    return file

class ClassFile:
    def __init__(self, data):
        pos=8
        def read(n):
            nonlocal pos
            pos+=n
            return data[pos-n:pos]
        def u(n=2):
            return int.from_bytes(read(n),"big")
        pool=[None]*u()
        i=1
        while i<len(pool):
            tag=u(1)
            if tag==1:
                pool[i]=read(u()).decode(errors="replace")
            elif tag in [7,8,16,19,20]:
                pool[i]=(tag,u())
            elif tag in [9,10,11,12,17,18]:
                pool[i]=(tag,u(),u())
            elif tag in [5,6]:
                read(8)
                i+=1
            else:
                read({3:4,4:4,15:3}[tag])
            i+=1
        def cls(i):
            return pool[pool[i][1]]
        self.refs=set()
        for item in pool:
            if isinstance(item,tuple) and item[0] in (9,10,11):
                typ,k,j=item
                _,n,d=pool[j]
                if cls(k).startswith("org/bukkit/"):
                    self.refs.add((cls(k),pool[n],pool[d],typ))
        self.flags=u()
        u()
        superclass=u()
        self.parents=([cls(superclass)] if superclass else [])+[cls(u()) for _ in range(u())]
        self.members=set()
        for kind in ("fields","methods"):
            for _ in range(u()):
                flags=u()
                name,descriptor=pool[u()],pool[u()]
                if flags&5:
                    self.members.add((name,descriptor))
                for _ in range(u()):
                    u()
                    read(u(4))

with zipfile.ZipFile(ROOT/"target/Warden.jar") as plugin:
    refs=set().union(*(ClassFile(plugin.read(n)).refs for n in plugin.namelist() if n.endswith(".class")))

failed=False
for version in VERSIONS:
    with zipfile.ZipFile(fetch(version)) as api:
        parsed={}
        def has(owner,n,d,t):
            if owner.startswith("java/"):
                return n in ("name","ordinal","toString","equals","hashCode","compareTo","getClass")
            if not owner.startswith("org/bukkit/"):
                return False
            if owner not in parsed:
                try:
                    parsed[owner]=ClassFile(api.read(owner+".class"))
                except KeyError:
                    return False
            target=parsed[owner]
            if t in (10,11) and bool(target.flags&512)!=(t==11):
                return False
            return (n,d) in target.members or any(has(p,n,d,0) for p in target.parents)
        missing=sorted(r for r in refs if not has(*r))
        print(version, len(refs)-len(missing),"of",len(refs),"resolved", *missing)
        failed|=bool(missing)
sys.exit(int(failed))
