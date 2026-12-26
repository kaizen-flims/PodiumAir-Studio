package air.podium.studio

import android.app.*
import android.content.Intent
import android.graphics.Color
import android.media.*
import android.os.Bundle
import android.view.*
import android.widget.*
import java.io.File
import java.util.UUID
import java.util.concurrent.Executors

class StudioActivity: Activity() {
    private val disk = Executors.newSingleThreadExecutor()
    private val sound = Executors.newSingleThreadExecutor()
    private val projects by lazy { Projects(File(filesDir,"projects")) }
    private lateinit var page: LinearLayout
    private var current: UUID? = null
    private var history = History(Song("Untitled"))
    private val song get() = history.song
    private var mix: File? = null
    @Volatile private var session = 0
    @Volatile private var exporting = false
    private val accent = Color.rgb(244,83,65)
    private fun dp(n:Int) = (resources.displayMetrics.density*n).toInt()
    private fun say(s:String) = runOnUiThread {
        if(!isDestroyed) Toast.makeText(this,s,Toast.LENGTH_LONG).show()
    }
    private fun LinearLayout.label(s:String,size:Float=17f) {
        addView(TextView(context).apply {
            text=s
            textSize=size
            setPadding(0,dp(14),0,dp(10))
            setTextColor(Color.WHITE)
        })
    }
    private fun LinearLayout.action(s:String, active:Boolean=false, click:()->Unit) {
        addView(Button(context).apply {
            text=s
            isAllCaps=false
            minWidth=dp(48)
            minimumWidth=dp(48)
            minHeight=dp(48)
            setTextColor(Color.WHITE)
            backgroundTintList=android.content.res.ColorStateList.valueOf(if(active) accent else Color.rgb(43,43,47))
            setOnClickListener { click() }
        })
    }
    private fun strip(content:LinearLayout.()->Unit) {
        page.addView(HorizontalScrollView(this).apply {
            addView(LinearLayout(context).apply(content))
        })
    }
    override fun onCreate(saved:Bundle?) {
        super.onCreate(saved)
        page=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL
            setPadding(dp(16),dp(28),dp(16),dp(40))
        }
        setContentView(ScrollView(this).apply {
            fitsSystemWindows=true
            setBackgroundColor(Color.rgb(17,17,19))
            addView(page)
        })
        mix=saved?.getString("mix")?.let { File(it) }
        val id=saved?.getString("project")?.let { UUID.fromString(it) }
        if(id==null) library() else open(id)
    }
    override fun onSaveInstanceState(out:Bundle) {
        out.putString("project",current?.toString())
        out.putString("mix",mix?.path)
        super.onSaveInstanceState(out)
    }
    private fun prompt(title:String, initial:String, onTitle:(String)->Unit) {
        val field=EditText(this).apply { setText(initial); selectAll(); setSingleLine() }
        AlertDialog.Builder(this).setTitle(title).setView(field).setNegativeButton("Cancel",null)
            .setPositiveButton("Save"){ _,_->field.text.toString().trim().takeIf { it.isNotBlank() }?.let(onTitle) }.show()
    }
    private fun library() {
        session++
        current=null
        page.removeAllViews()
        page.label("Projects",32f)
        page.action("New project",true) {
            prompt("New project","Untitled"){ name->
                val tracks=listOf(Voice.KICK,Voice.SNARE,Voice.HAT,Voice.BASS,Voice.KEYS).map {
                    Track(it.name.lowercase().replaceFirstChar(Char::uppercase),it)
                }
                disk.execute {
                    runCatching { projects.create(Song(name,tracks=tracks)) }
                        .onSuccess { runOnUiThread { if(!isDestroyed) open(it) } }
                        .onFailure { say("Could not create project") }
                }
            }
        }
        disk.execute {
            val items=projects.list().map { it to runCatching { projects.load(it).title }.getOrNull() }
            runOnUiThread {
                if(!isDestroyed && current==null) items.forEach { (id,title)->
                    page.action(title ?: "Unreadable project · $id"){ open(id) }
                }
            }
        }
    }
    private fun open(id:UUID) {
        disk.execute {
            runCatching { projects.load(id) }.onFailure { say("Could not open project") }.onSuccess {
                runOnUiThread {
                    if(!isDestroyed) {
                        current=id
                        history=History(it)
                        editor()
                    }
                }
            }
        }
    }
    private fun commit(next:Song=song) {
        val id=current ?: return
        history.edit(next)
        disk.execute { runCatching { projects.save(id,next) }.onFailure { say("Save failed. Check free space.") } }
        editor()
    }
    private fun editor() {
        session++
        page.removeAllViews()
        page.label(song.title,28f)
        strip {
            action("Projects"){library()}
            action("Rename"){prompt("Rename project",song.title){ commit(song.copy(title=it)) }}
            action("Duplicate"){
                val copy=song.copy(title=song.title+" copy")
                disk.execute { runCatching { projects.create(copy) }.onSuccess { runOnUiThread { library() } }.onFailure { say("Copy failed") } }
            }
            action("Undo"){history.undo();commit()}
            action("Redo"){history.redo();commit()}
        }
        strip {
            action("Play",true){play()}
            action("Stop"){session++}
            action("${song.tempo} BPM"){
                prompt("Tempo · 20 to 400 BPM",song.tempo.toString()){
                    val tempo=it.toIntOrNull()
                    if(tempo!=null && tempo in 20..400) commit(song.copy(tempo=tempo)) else say("Enter 20 to 400")
                }
            }
            action("Export WAV"){export()}
        }
        page.label("Step sequencer · 1/16",15f)
        val scroller=HorizontalScrollView(this)
        val grid=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
        scroller.addView(grid)
        page.addView(scroller)
        val oldX=scrollX
        song.tracks.forEachIndexed { i,t->
            fun replace(track:Track)=commit(song.copy(tracks=song.tracks.toMutableList().apply { set(i,track) }))
            grid.label(t.name)
            grid.addView(LinearLayout(this).apply {
                action("Mute",t.mute){ this@StudioActivity.scrollX=scroller.scrollX; replace(t.copy(mute=!t.mute)) }
                action("Solo",t.solo){ this@StudioActivity.scrollX=scroller.scrollX; replace(t.copy(solo=!t.solo)) }
                repeat(16){ step->
                    val tick=step*PPQ/4L
                    val hits=t.clips.filter { it.at==tick }
                    action((step+1).toString(),hits.isNotEmpty()){
                        this@StudioActivity.scrollX=scroller.scrollX
                        val clips=if(hits.isEmpty()) t.clips+Clip(tick,PPQ/4L,if(t.voice==Voice.BASS) 36 else 60,fadeOut=18)
                            else t.clips-hits.toSet()
                        replace(t.copy(clips=clips))
                    }
                }
            })
        }
        scroller.post { scroller.scrollTo(oldX,0) }
    }
    private var scrollX=0
    private fun snapshot():Song? {
        if(song.tracks.none { it.clips.isNotEmpty() }) { say("Add a step first"); return null }
        return song
    }
    private fun play(){
        val take=snapshot() ?: return
        val token=++session
        sound.execute {
            runCatching {
                val engine=Transport(take,48000)
                val out=AudioTrack.Builder().setAudioFormat(AudioFormat.Builder().setSampleRate(48000)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
                    .setBufferSizeInBytes(maxOf(16384,AudioTrack.getMinBufferSize(48000,12,2))).build()
                try {
                    out.play()
                    val buf=ShortArray(2048)
                    while(session==token && engine.frame<engine.end){
                        val n=engine.read(buf)*2
                        var pos=0
                        while(pos<n && session==token) {
                            val count=out.write(buf,pos,n-pos)
                            check(count>0)
                            pos+=count
                        }
                    }
                    while(session==token && out.playbackHeadPosition.toLong()<engine.end) Thread.sleep(10)
                } finally { out.release() }
            }.onFailure { say("Playback interrupted") }
        }
    }
    private fun export(){
        val take=snapshot() ?: return
        if(exporting) return
        session++
        exporting=true
        say("Rendering stereo WAV…")
        sound.execute {
            try {
                val tag=if(BuildConfig.BRANDED_EXPORT) spokenSignature(applicationContext) else null
                val file=File.createTempFile("mix",".wav",cacheDir)
                renderWav(file,Transport(take,48000),tag){ _,_->check(!isDestroyed) }
                runOnUiThread {
                    if(!isDestroyed) {
                        mix=file
                        startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).setType("audio/wav")
                            .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,take.title+".wav"),42)
                    } else file.delete()
                }
            } catch(e:Exception){say("Export failed · ${e.message}")}
            finally { exporting=false }
        }
    }
    @Deprecated("Platform document picker")
    override fun onActivityResult(request:Int,result:Int,data:Intent?) {
        super.onActivityResult(request,result,data)
        if(request!=42) return
        val file=mix ?: return
        mix=null
        val uri=data?.data
        disk.execute {
            try {
                if(result==RESULT_OK && uri!=null) {
                    checkNotNull(contentResolver.openOutputStream(uri,"wt")).use { out-> file.inputStream().use { it.copyTo(out) } }
                    say("WAV saved")
                }
            } catch(e:Exception){ say("Could not save WAV") }
            finally { file.delete() }
        }
    }
    override fun onStop(){session++;super.onStop()}
    override fun onDestroy(){disk.shutdown();sound.shutdownNow();super.onDestroy()}
}
