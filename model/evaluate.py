import os
os.environ['OPENBLAS_NUM_THREADS']='2'
import numpy as np,zipfile,io,re,pathlib
from PIL import Image
import sys
z=zipfile.ZipFile(sys.argv[1])
classes=['cardboard','paper','plastic','glass','metal','trash']
def feat(im):
 a=np.asarray(im,dtype=int)[::4,::4]
 r,g,b=a.transpose(2,0,1)
 v=[r//16,g//16,b//16,(r-g+255)//16,(g-b+255)//16,abs(g-np.roll(g,1,1))//16]
 return np.concatenate([np.bincount(x.flatten(),minlength=n)/x.size for x,n in zip(v,[16,16,16,32,32,16])])
def load(split):
 X=[];Y=[];N=[]
 for row in open(pathlib.Path(__file__).parent / ('one-indexed-files-notrash_'+split+'.txt')):
  f=row.split()[0];c=re.match('[a-z]+',f)[0]
  if f in ['glass115.jpg','metal91.jpg','glass176.jpg','plastic152.jpg','glass389.jpg','plastic332.jpg']:continue
  name='dataset-resized/'+c+'/'+f
  im=Image.open(io.BytesIO(z.read(name)))
  X.append(feat(im));Y.append(classes.index(c));N.append(name)
 return np.array(X),np.eye(6)[Y],N
w=np.fromfile(pathlib.Path(__file__).resolve().parents[1]/'app/src/main/assets/net.bin',dtype='>f4')
for split in ['val','test']:
 x,y,n=load(split)
 h=np.maximum(0,(x-w[:128])/w[128:256]@w[256:8448].reshape(128,64)+w[8448:8512])
 l=h@w[8512:-6].reshape(64,6)+w[-6:]
 p=np.exp(l-l.max(1,keepdims=True))
 p/=p.sum(1,keepdims=True)
 ok=p.argmax(1)==y.argmax(1)
 keep=p.max(1)>=.8
 print(split,'correct',sum(ok),'total',len(x),'accuracy',ok.mean(),'accepted',sum(keep),'correct accepted',sum(ok&keep))
 for i,c in enumerate(classes):
  mask=y[:,i]==1
  print(c,sum(ok&mask),sum(mask))

