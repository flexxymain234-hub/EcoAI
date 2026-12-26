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
import csv, hashlib
import matplotlib
matplotlib.use('Agg')
import matplotlib.pyplot as plt
from matplotlib.ticker import PercentFormatter

def save(name, header, rows):
 with open(name+'.csv','w',encoding='utf-8-sig',newline='') as f:
  writer=csv.writer(f)
  writer.writerow(header)
  writer.writerows(rows)

def draw(name):
 plt.tight_layout()
 plt.savefig(name+'.png',dpi=200,bbox_inches='tight')
 plt.close()

history=[]
for epoch in range(90):
 for idx in np.array_split(rng.permutation(len(x)),28):
  X=x[idx];h,p=pred(X);g=(p-y[idx])/len(idx);q=(g@c.T)*(h>0)
  for w,dw in zip(weights,[X.T@q,q.sum(0),h.T@g,g.sum(0)]):w-=.04*dw
 pt=pred(t)[1]
 history.append([epoch+1, (pred(x)[1].argmax(1)==y.argmax(1)).mean(), (pt.argmax(1)==u.argmax(1)).mean()])
save('epochs',['epoch','train_accuracy','validation_accuracy'],history)
raw=np.concatenate([q.flatten() for q in [m,s]+weights]).astype('>f4').tobytes()
sha=hashlib.sha256(raw).hexdigest()
print('SHA256',sha)
assert sha=='1375498a4e511e575c5f178fd6b0b9c19d8f1fc47ec82be56c4faaf80df63dde'
w=np.frombuffer(raw,dtype='>f4')
X,Y,names=load('test')
h=np.maximum(0,(X-w[:128])/w[128:256]@w[256:8448].reshape(128,64)+w[8448:8512])
l=h@w[8512:-6].reshape(64,6)+w[-6:]
p=np.exp(l-l.max(1,keepdims=True))
p/=p.sum(1,keepdims=True)
guess=p.argmax(1)
truth=Y.argmax(1)
ok=guess==truth
conf=p.max(1)
save('predictions',['file','true','prediction','score','accepted_at_0.80'],[(f,classes[i],classes[j],q,int(q>=.8)) for f,i,j,q in zip(names,truth,guess,conf)])
cm=np.zeros((6,6),int)
np.add.at(cm,(truth,guess),1)
save('confusion',['true/predicted']+classes,([c,*row] for c,row in zip(classes,cm)))
tp=cm.diagonal()
precision=tp/cm.sum(0)
recall=tp/cm.sum(1)
f1=2*tp/(cm.sum(0)+cm.sum(1))
print(cm,precision,recall,f1,f1.mean(),history[0],history[-1])
save('classes',['class','count','precision','recall','F1'],zip(classes,cm.sum(1),precision,recall,f1))
rows=[]
for threshold in [0,.5,.6,.7,.75,.8,.85,.9,.95]:
 keep=conf>=threshold
 rows.append([threshold,keep.sum(),ok[keep].sum(),keep.mean(),ok[keep].mean()])
print(rows)
save('thresholds',['threshold','answered','correct','coverage','selective_accuracy'],rows)
green='#09654f'
gold='#b24d18'
plt.rcParams.update({'font.size':12,'text.color':'#152b36','axes.spines.top':False,'axes.spines.right':False,'axes.edgecolor':'#849ea0','axes.axisbelow':True})
def chart(xs,first,second,labels,name,xlabel):
 fig,ax=plt.subplots(figsize=(8,3.55))
 ax.grid(axis='y',color='#d9e3e3')
 ax.yaxis.set_major_formatter(PercentFormatter(1,decimals=0))
 for ys,color,label,ls in [(first,green,labels[0],'-'),(second,gold,labels[1],'--')]:
  ax.plot(xs,ys,ls,color=color,label=label,lw=2.3,marker='o' if len(xs)<12 else None)
 ax.legend(frameon=False,ncol=2,loc='lower center',bbox_to_anchor=(0.5,1.0))
 ax.set_xlabel(xlabel)
 if name=='threshold':
  ax.set_xticks(xs,[str(v).replace('.',',') for v in xs])
  ax.axvline(.8,color='#495e75',ls=':',lw=1.6)
  for yval in [first[4],second[4]]:
   ax.annotate(f'{yval*100:.1f} %'.replace('.',','),(.8,yval),xytext=(-55,-19 if yval<.7 else -20),textcoords='offset points',weight='bold')
 draw(name)
chart(*np.array(history).T,['Обучение','Проверка'],'learning','Эпоха')
a=np.array(rows[1:])
chart(a[:,0],a[:,3],a[:,4],['Доля ответов','Верно среди ответов'],'threshold','Порог уверенности')
labels=['Картон','Бумага','Пластик','Стекло','Металл','Прочее']
fig,ax=plt.subplots(figsize=(8,4.6))
from matplotlib.colors import LinearSegmentedColormap
ax.imshow(cm,cmap=LinearSegmentedColormap.from_list('green',['#eff6f5',green]),aspect='auto')
ax.set_xticks(range(6),labels)
ax.set_yticks(range(6),labels)
ax.xaxis.tick_top()
ax.xaxis.set_label_position('top')
ax.set_xlabel('Прогноз модели',labelpad=12,weight='bold')
ax.set_ylabel('Метка в TrashNet',labelpad=8,weight='bold')
ax.tick_params(length=0,pad=7)
for i,j in np.ndindex(cm.shape):
 ax.text(j,i,str(cm[i,j]),va='center',ha='center',color='white' if cm[i,j]>42 else '#143a34',weight='bold' if i==j else 'normal',fontsize=14)
draw('matrix')

