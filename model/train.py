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
x,y,_=load('train')
t,u,n=load('val')
m=x.mean(0);s=x.std(0)+.001
x=(x-m)/s;t=(t-m)/s
rng=np.random.default_rng(42)
weights=[rng.normal(size=(128,64))*.1,np.zeros(64),rng.normal(size=(64,6))*.1,np.zeros(6)]
a,b,c,d=weights
def pred(X):
 h=np.maximum(0,X@a+b);l=h@c+d
 p=np.exp(l-l.max(1,keepdims=True));return h,p/p.sum(1,keepdims=True)
for epoch in range(90):
 for idx in np.array_split(rng.permutation(len(x)),28):
  X=x[idx];h,p=pred(X);g=(p-y[idx])/len(idx);q=(g@c.T)*(h>0)
  for w,dw in zip(weights,[X.T@q,q.sum(0),h.T@g,g.sum(0)]):w-=.04*dw
folder=pathlib.Path.cwd();folder.mkdir(exist_ok=True)
np.concatenate([w.flatten() for w in [m,s]+weights]).astype('>f4').tofile(folder/'net.bin')
p=pred(t)[1]
print('validation accuracy',np.mean(p.argmax(1)==u.argmax(1)))
print(len(x), len(t), (p.argmax(1)==u.argmax(1)).sum())
