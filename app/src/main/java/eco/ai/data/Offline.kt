package eco.ai.data
import eco.ai.core.*
import android.content.Context
import kotlin.math.*
fun classify(ctx:Context,path:String):Recognition {
 val im=android.graphics.BitmapFactory.decodeFile(path)
 val x=DoubleArray(128)
 var count=0
 for(y in 0 until im.height step 4){
  var prev=(im.getPixel((im.width-1)/4*4,y) shr 8) and 255
  for(k in 0 until im.width step 4){
   val p=im.getPixel(k,y)
   val r=(p shr 16) and 255
   val g=(p shr 8) and 255
   val b=p and 255
   x[r/16]++;x[16+g/16]++;x[32+b/16]++
   x[48+(r-g+255)/16]++;x[80+(g-b+255)/16]++;x[112+abs(g-prev)/16]++
   prev=g;count++
  }
 }
 im.recycle()
 val logits=java.io.DataInputStream(ctx.assets.open("net.bin").buffered()).use { stream ->
  fun read()=stream.readFloat().toDouble()
  for(i in x.indices) x[i]=x[i]/count-read()
  for(i in x.indices) x[i]/=read()
  fun layer(v:DoubleArray,n:Int):DoubleArray {
   val out=DoubleArray(n)
   for(z in v) for(j in out.indices) out[j]+=z*read()
   for(j in out.indices) out[j]+=read()
   return out
  }
  val h=layer(x,64)
  for(i in h.indices) h[i]=maxOf(h[i],0.0)
  layer(h,6)
 }
 val id=logits.indices.maxBy { logits[it] }
 val score=1.0/logits.sumOf { exp(it-logits[id]) }
 val label=listOf("Картон","Бумага","Пластик","Стекло","Металл","Прочие отходы")[id]
 val cat=listOf(WasteCategory.PAPER,WasteCategory.PAPER,WasteCategory.PLASTIC,WasteCategory.GLASS,WasteCategory.METAL,WasteCategory.MIXED)[id]
 return Recognition(label,label,score,cat,if(id==0) "Сдайте чистую коробку в пункт приёма макулатуры. Уточните, принимают ли там этот вид картона." else "Уточните правила приёма в вашем городе.",if(id==0) "Снимите плёнку и крупные куски скотча. Сложите коробку плоско и храните в сухом месте." else "",listOf("Какая маркировка на упаковке?"),if(id==0) "https://sobirator.ru/chto-kuda-sdavat/fraktsii-chto-kuda_5.html" else "","offline",false)
}
