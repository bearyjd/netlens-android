import zipfile,io,sys,os
s,o=sys.argv[1:3];os.makedirs(o,exist_ok=True)
for n in sorted(os.listdir(s)):
    z=zipfile.ZipFile(os.path.join(s,n))
    if n.endswith('.capex'): z=zipfile.ZipFile(io.BytesIO(z.read('original_apex')))
    b=n.rsplit('.',1)[0].replace('com.google.android','com.android').replace('tzdata6','tzdata').replace('com.google.mainline','com.mainline')
    open(os.path.join(o,b+'.img'),'wb').write(z.read('apex_payload.img'));print(b)
