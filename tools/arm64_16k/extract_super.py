import struct,sys,os
# Extract logical partitions from an Android super image inside a GPT disk image.
src,out=sys.argv[1],sys.argv[2]
f=open(src,'rb')
f.seek(512);h=f.read(92);lba,=struct.unpack('<Q',h[72:80]);n,sz=struct.unpack('<II',h[80:88])
f.seek(lba*512);t=f.read(n*sz)
for i in range(n):
    e=t[i*sz:(i+1)*sz]
    a,b=struct.unpack('<QQ',e[32:48])
    if not a: continue
    name=e[56:128].decode('utf-16le').rstrip('\0');print('gpt',name,a,b)
    base=a*512
    f.seek(base+4096);g=f.read(4)
    if struct.unpack('<I',g)[0]!=0x616c4467: continue
    f.seek(base+4096);geo=f.read(52);maxs,slots,_=struct.unpack('<III',geo[40:52])
    f.seek(base+4096+8192);m=f.read(maxs)
    assert struct.unpack('<I',m[:4])[0]==0x414C5030
    hs,=struct.unpack('<I',m[8:12])
    d=struct.unpack('<12I',m[80:128]);T=m[hs:]
    po,pn,ps,eo,en,es=d[:6]
    for k in range(pn):
        p=T[po+k*ps:po+(k+1)*ps];nm=p[:36].rstrip(b'\0').decode();_,fe,ne,_g=struct.unpack('<4I',p[36:52])
        if not ne: print('lp',nm,'empty');continue
        tot=0
        with open(os.path.join(out,nm+'.img'),'wb') as o:
            for x in range(fe,fe+ne):
                q=T[eo+x*es:eo+(x+1)*es];ns,ty,td,ts=struct.unpack('<QIQI',q[:24])
                if ty: o.seek(ns*512,1);continue
                f.seek(base+td*512);left=ns*512;tot+=left
                while left: 
                    c=f.read(min(left,1<<24));o.write(c);left-=len(c)
        print('lp',nm,tot)
