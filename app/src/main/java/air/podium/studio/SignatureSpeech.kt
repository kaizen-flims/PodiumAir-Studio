package air.podium.studio

import android.content.Context
import android.media.AudioFormat
import android.os.Bundle
import android.speech.tts.*
import java.io.*
import java.nio.*
import java.util.concurrent.*

// Only the final Podium Air mix calls this. No synthesized audio enters project state.
fun spokenSignature(context: Context):Signature {
    val init=CompletableFuture<Int>()
    val tts=TextToSpeech(context) { init.complete(it) }
    val scratch=File.createTempFile("signature",".wav",context.cacheDir)
    try {
        check(init.get(12,TimeUnit.SECONDS)==TextToSpeech.SUCCESS) { "Enable Android text to speech" }
        val offline=tts.voices?.filter { it.locale.language=="en" && !it.isNetworkConnectionRequired }
            ?.maxByOrNull { it.quality } ?: error("Install an offline English voice in Android settings")
        check(tts.setVoice(offline)==TextToSpeech.SUCCESS) { "English voice unavailable" }
        val done=CompletableFuture<Boolean>()
        val audio=ByteArrayOutputStream()
        var rate=0
        var channels=0
        tts.setOnUtteranceProgressListener(object:UtteranceProgressListener(){
            override fun onStart(id:String) {}
            override fun onError(id:String) { done.complete(false) }
            override fun onDone(id:String) { done.complete(true) }
            override fun onBeginSynthesis(id:String,sampleRateInHz:Int,audioFormat:Int,channelCount:Int) {
                if(audioFormat!=AudioFormat.ENCODING_PCM_16BIT || channelCount !in 1..2) done.complete(false)
                rate=sampleRateInHz
                channels=channelCount
            }
            override fun onAudioAvailable(id:String,bytes:ByteArray) { audio.write(bytes) }
        })
        check(tts.synthesizeToFile(TAGLINE,Bundle(),scratch,"studio")==TextToSpeech.SUCCESS)
        check(done.get(30,TimeUnit.SECONDS) && rate>0 && channels>0 && audio.size()>0) {
            "The offline voice did not return PCM16 audio"
        }
        val src=ByteBuffer.wrap(audio.toByteArray()).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        val frames=src.limit()/channels
        val out=ShortArray((frames*48000L/rate).toInt()*2) { i->
            val pos=(i/2)*rate.toDouble()/48000
            val a=pos.toInt()
            val b=minOf(frames-1,a+1)
            val ch=i%channels
            (src[a*channels+ch]*(1-(pos-a))+src[b*channels+ch]*(pos-a)).toInt().toShort()
        }
        check(out.any { it.toInt()!=0 }) { "Empty voice output" }
        return Signature(TAGLINE,48000,out)
    } finally { tts.shutdown(); scratch.delete() }
}
