package jp.pianopulse;

import android.app.Activity;
import android.content.SharedPreferences;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.widget.Toast;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Button;
import android.widget.SeekBar;
import android.widget.NumberPicker;
import android.widget.CheckBox;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.text.TextUtils;
import android.app.ProgressDialog;
import android.app.AlertDialog;
import java.io.*;
import java.util.zip.ZipFile;
import java.util.zip.ZipEntry;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import android.content.res.AssetFileDescriptor;
import android.graphics.*;
import android.media.*;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.SparseIntArray;
import android.view.*;

public final class MainActivity extends Activity {
    private static final int PICK_MEDIA=301, PICK_BACKGROUND=302, PICK_LAYER_PACK=303,
        EXPORT_BACKUP=304, IMPORT_BACKUP=305, PICK_MELODY_PACK=307;
    private final ExecutorService importWorker=Executors.newSingleThreadExecutor();
    private volatile long importSession;
    private File importedFile;
    private String importedTitle="取り込んだ曲";
    private java.util.List<Chart.DetectedPitch> importedPitches;
    private long importedDuration;
    private int importedBpm=120;
    private boolean importedMelodyTracked;
    private boolean importedMelodyOnly=true,importedAutoVolume=true;
    private double importedSourcePeak,importedSourceRms;
    private android.media.audiofx.LoudnessEnhancer importedBoost;
    private float[] importedWaveform;
    private String importedHash="";
    private EditableChart[] importedEdits=new EditableChart[ImportedChartBuilder.NAMES.length];
    private MediaPlayer soundtrack;
    private boolean soundtrackStarted;
    private boolean soundtrackFailed, soundtrackCompleted;
    private boolean mediaSeeking;
    private long completionChartTime, completionUptime;
    private boolean videoTrack, videoFrameReady, videoSurfaceAttached;
    private TextureView videoTexture;
    private int videoWidth,videoHeight;
    private PulseView game;
    private FlagshipSong flagshipSong;

    private boolean containsVideo(File file) {
        MediaExtractor extractor=new MediaExtractor();
        try{
            extractor.setDataSource(file.getAbsolutePath());
            for(int i=0;i<extractor.getTrackCount();i++){
                String mime=extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME);
                if(mime!=null && mime.startsWith("video/"))return true;
            }
        }catch(Exception ignored){
            // Audio-only fallback, not an import failure.
        }finally{extractor.release();}
        return false;
    }
    private void videoSurface(){
        if(!videoTrack || game==null || !game.videoEnabled
            || soundtrack==null || videoTexture==null || !videoTexture.isAvailable())return;
        Surface surface=new Surface(videoTexture.getSurfaceTexture());
        try{
            soundtrack.setSurface(surface);
            videoSurfaceAttached=true;
            videoFrameReady=false;
        }catch(Exception ignored){
            videoSurfaceAttached=false;
            videoFrameReady=false;
        }finally{surface.release();}
        fitVideoToScreen();
    }
    private void fitVideoToScreen(){
        if(videoTexture==null || videoWidth<=0 || videoHeight<=0)return;
        float w=videoTexture.getWidth(),h=videoTexture.getHeight();
        if(w<=0 || h<=0)return;
        float videoAspect=videoWidth/(float)videoHeight, viewAspect=w/h;
        float sx=1f,sy=1f;
        if(videoAspect>viewAspect)sx=videoAspect/viewAspect;
        else sy=viewAspect/videoAspect;
        Matrix crop=new Matrix();
        crop.setScale(sx,sy,w/2f,h/2f);
        videoTexture.setTransform(crop);
    }
    private boolean usingVideoFrame(){
        return PlaybackTimeline.useVideo(game!=null && game.song==3,
            game!=null && game.videoEnabled,videoTrack,
            videoTexture!=null && videoTexture.isAvailable() &&
                videoSurfaceAttached,videoFrameReady);
    }

    private void exportBackup(){
        Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/zip");
        intent.putExtra(Intent.EXTRA_TITLE,BackupCodec.FILE_NAME);
        try{startActivityForResult(intent,EXPORT_BACKUP);}
        catch(Exception error){
            Toast.makeText(this,"バックアップ保存先を開けません: "+
                error.getMessage(),Toast.LENGTH_LONG).show();
        }
    }
    private void pickRestoreBackup(){
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/zip");
        try{startActivityForResult(intent,IMPORT_BACKUP);}
        catch(Exception error){
            Toast.makeText(this,"バックアップを選択できません: "+
                error.getMessage(),Toast.LENGTH_LONG).show();
        }
    }
    private void saveBackup(Uri uri){
        importWorker.execute(()->{
            try(OutputStream out=getContentResolver().openOutputStream(uri,"w")){
                if(out==null)throw new IOException("保存先が開けません");
                int count=BackupCodec.write(out,
                    getSharedPreferences("pulse",MODE_PRIVATE).getAll());
                runOnUiThread(()->Toast.makeText(this,
                    "バックアップを保存しました（"+count+"項目）",
                    Toast.LENGTH_LONG).show());
            }catch(Exception error){
                final String reason=error.getMessage();
                runOnUiThread(()->Toast.makeText(this,
                    "バックアップ保存失敗: "+reason,Toast.LENGTH_LONG).show());
            }
        });
    }
    private void restoreBackup(Uri uri){
        importWorker.execute(()->{
            try(InputStream in=getContentResolver().openInputStream(uri)){
                if(in==null)throw new IOException("バックアップを開けません");
                // Parse and validate the ENTIRE archive before showing
                // confirmation. No partial modifications on corrupted data.
                Map<String,Object> restored=BackupCodec.read(in);
                int charts=0,records=restored.size();
                for(String key:restored.keySet())
                    if(BackupCodec.isEdited(key))charts++;
                final int edited=charts;
                runOnUiThread(()->new AlertDialog.Builder(this)
                    .setTitle("バックアップの復元")
                    .setMessage("設定・自己ベスト・編集譜面を上書き/統合します。\n"+
                        records+"項目（編集譜面"+edited+"件）。\n\n"+
                        "音源や動画は含まれません。以前の曲は同じファイルを"+
                        "再度取り込んでください。")
                    .setNegativeButton("キャンセル",null)
                    .setPositiveButton("復元する",(dialog,which)->{
                        SharedPreferences.Editor editor=
                            getSharedPreferences("pulse",MODE_PRIVATE).edit();
                        for(Map.Entry<String,Object> item:restored.entrySet()){
                            Object value=item.getValue();
                            if(value instanceof String)
                                editor.putString(item.getKey(),(String)value);
                            else if(value instanceof Boolean)
                                editor.putBoolean(item.getKey(),(Boolean)value);
                            else if(value instanceof Integer)
                                editor.putInt(item.getKey(),(Integer)value);
                        }
                        if(!editor.commit()){
                            Toast.makeText(this,"復元を保存できませんでした",
                                Toast.LENGTH_LONG).show();
                            return;
                        }
                        importedEdits=new EditableChart[ImportedChartBuilder.NAMES.length];
                        if(game!=null)game.reloadRestoredSettings();
                        Toast.makeText(this,"復元完了："+records+"項目",
                            Toast.LENGTH_LONG).show();
                    }).show());
            }catch(Exception error){
                final String reason=error.getMessage();
                runOnUiThread(()->new AlertDialog.Builder(this)
                    .setTitle("バックアップを読み込めません")
                    .setMessage(reason+"\n元のデータは変更していません。")
                    .setPositiveButton("OK",null).show());
            }
        });
    }
    private void pickBackground(){
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("image/*");
        try{startActivityForResult(i,PICK_BACKGROUND);}
        catch(Exception error){
            Toast.makeText(this,"画像を選択できません: "+error.getMessage(),
                Toast.LENGTH_LONG).show();
        }
    }
    private void pickLayerPack(){
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("application/zip");
        try{startActivityForResult(i,PICK_LAYER_PACK);}
        catch(Exception e){
            Toast.makeText(this,"ZIPを選択できません: "+e.getMessage(),
                Toast.LENGTH_LONG).show();
        }
    }
    private void importLayerPack(Uri uri){
        importWorker.execute(()->{
            File pending=new File(getCacheDir(),
                "pianopulse-layers-"+System.nanoTime()+".zip");
            File destination=new File(getFilesDir(),ArtPackValidator.PACK_FILE);
            File backup=new File(getFilesDir(),ArtPackValidator.PACK_FILE+".previous");
            try{
                try(InputStream in=getContentResolver().openInputStream(uri);
                    OutputStream out=new BufferedOutputStream(new FileOutputStream(pending))){
                    if(in==null)throw new IOException("ZIPを開けません");
                    byte[] bytes=new byte[64*1024];int n;long total=0;
                    while((n=in.read(bytes))!=-1){
                        total+=n;
                        if(total>ArtPackValidator.MAX_ARCHIVE_BYTES)
                            throw new IOException("アートパックは14MB以下にしてください");
                        out.write(bytes,0,n);
                    }
                }
                ArtPackValidator.Info info=ArtPackValidator.validate(pending);
                // Validate actual Android decodability, not only PNG headers.
                try(ZipFile zip=new ZipFile(pending)){
                    for(String name:new String[]{ArtPackValidator.SCENE,
                            ArtPackValidator.WATER,ArtPackValidator.FOG,
                            ArtPackValidator.FOREGROUND}){
                        ZipEntry entry=zip.getEntry(name);
                        if(entry==null)continue; // optional water layer
                        BitmapFactory.Options opts=new BitmapFactory.Options();
                        opts.inPreferredConfig=Bitmap.Config.ARGB_8888;
                        opts.inSampleSize=4;opts.inScaled=false;
                        try(InputStream in=zip.getInputStream(entry)){
                            Bitmap bitmap=BitmapFactory.decodeStream(in,null,opts);
                            if(bitmap==null)
                                throw new IOException(name+" を画像として読み込めません");
                            bitmap.recycle();
                        }
                    }
                }
                if(backup.exists()&&!backup.delete())
                    throw new IOException("前回のバックアップを削除できません");
                boolean hadPrevious=destination.isFile();
                if(hadPrevious && !destination.renameTo(backup))
                    throw new IOException("以前の画像を退避できません");
                if(!pending.renameTo(destination)){
                    if(hadPrevious)backup.renameTo(destination);
                    throw new IOException("新しい画像の保存に失敗しました");
                }
                backup.delete();
                // Pack overrides former standalone artwork. No old image loss
                // on failed ZIP validation or failed renaming.
                File standalone=new File(getFilesDir(),ScenicBackdrop.CUSTOM_FILE);
                if(standalone.exists())standalone.delete();
                runOnUiThread(()->{
                    game.stage.reloadBackdrop(this);
                    game.invalidate();
                    Toast.makeText(this,"4層アートパックを適用しました ("+
                        info.width+"×"+info.height+")",
                        Toast.LENGTH_LONG).show();
                });
            }catch(Exception error){
                final String message=error.getMessage();
                runOnUiThread(()->Toast.makeText(this,
                    "レイヤーZIPを適用できません: "+message,Toast.LENGTH_LONG).show());
            }finally{pending.delete();}
        });
    }

    private void importBackground(Uri uri){
        importWorker.execute(()->{
            File staged=new File(getCacheDir(),"pianopulse-artwork-pending");
            try{
                try(InputStream in=getContentResolver().openInputStream(uri);
                    OutputStream out=new BufferedOutputStream(new FileOutputStream(staged))){
                    if(in==null)throw new IOException("画像を開けません");
                    byte[] buffer=new byte[64*1024];
                    int n;long bytes=0;
                    while((n=in.read(buffer))!=-1){
                        bytes+=n;
                        if(bytes>10L*1024*1024)
                            throw new IOException("背景画像は10MB以下を選んでください");
                        out.write(buffer,0,n);
                    }
                }
                BitmapFactory.Options check=new BitmapFactory.Options();
                check.inJustDecodeBounds=true;
                BitmapFactory.decodeFile(staged.getAbsolutePath(),check);
                if(check.outWidth<256 || check.outHeight<256 ||
                    check.outWidth>12000 || check.outHeight>12000)
                    throw new IOException("対応する画像は256px以上、12000px以下です");
                // If a layer pack is active, a standalone image must supersede it.
                File destination=new File(getFilesDir(),ScenicBackdrop.CUSTOM_FILE);
                if(destination.exists() && !destination.delete())
                    throw new IOException("以前の画像を更新できません");
                if(!staged.renameTo(destination)){
                    try(InputStream in=new FileInputStream(staged);
                        OutputStream out=new FileOutputStream(destination)){
                        byte[] buffer=new byte[64*1024];int n;
                        while((n=in.read(buffer))!=-1)out.write(buffer,0,n);
                    }
                }
                File oldPack=new File(getFilesDir(),ArtPackValidator.PACK_FILE);
                if(oldPack.exists())oldPack.delete();
                runOnUiThread(()->{
                    game.stage.reloadBackdrop(this);
                    game.invalidate();
                    Toast.makeText(this,"背景画像を適用しました",Toast.LENGTH_SHORT).show();
                });
            }catch(Exception error){
                final String message=error.getMessage();
                runOnUiThread(()->Toast.makeText(this,
                    "背景を読み込めません: "+message,Toast.LENGTH_LONG).show());
            }finally{staged.delete();}
        });
    }
    private void resetBackground(){
        File custom=new File(getFilesDir(),ScenicBackdrop.CUSTOM_FILE);
        if(custom.exists() && !custom.delete()){
            Toast.makeText(this,"背景を削除できません",Toast.LENGTH_LONG).show();
            return;
        }
        File layers=new File(getFilesDir(),ArtPackValidator.PACK_FILE);
        if(layers.exists()&&!layers.delete()){
            Toast.makeText(this,"レイヤーパックを削除できません",Toast.LENGTH_LONG).show();
            return;
        }
        game.stage.reloadBackdrop(this);
        game.invalidate();
        Toast.makeText(this,"初期背景へ戻しました",Toast.LENGTH_SHORT).show();
    }

    /** Accept Android audio and video containers; copy to a private, seekable local file. */
    private void pickSongFile() {
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"audio/*","video/*","application/ogg"});
        try {startActivityForResult(i,PICK_MEDIA);}
        catch(Exception e){Toast.makeText(this,"ファイル選択が開けません: "+e.getMessage(),Toast.LENGTH_LONG).show();}
    }
    /** Select a melody pack only after its exact MP3/video has been imported. */
    private void pickMelodyPack(){
        if(importedFile==null || importedPitches==null ||
           importedHash==null || importedHash.isEmpty()){
            Toast.makeText(this,"最初に元のMP3を読み込んでください。",
                Toast.LENGTH_LONG).show();
            return;
        }
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/zip");
        intent.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{
            "application/zip","application/x-zip-compressed","application/octet-stream"});
        try{startActivityForResult(intent,PICK_MELODY_PACK);}
        catch(Exception error){
            Toast.makeText(this,"ZIPファイル選択画面を開けません。",
                Toast.LENGTH_LONG).show();
        }
    }

    private void importMelodyPack(Uri uri){
        if(uri==null || importedFile==null || game==null){
            Toast.makeText(this,"先に元のMP3を読み込んでください。",
                Toast.LENGTH_LONG).show();return;
        }
        final Map<Integer,EditableChart> score;
        final int keys=game.keyboardKeys;
        try(InputStream in=getContentResolver().openInputStream(uri)){
            score=ExternalMelodyPack.read(in,importedHash,importedDuration,keys);
        }catch(Exception error){
            showGameDialog(new AlertDialog.Builder(this)
                .setTitle("外部譜面を読み込めません")
                .setMessage(error.getMessage())
                .setPositiveButton("OK",null));
            return;
        }
        String prefix=keys==24?"edited-v3-24:":"edited-v2:";
        String storedPrefix=prefix+importedHash+":";
        SharedPreferences prefs=getSharedPreferences("pulse",MODE_PRIVATE);
        int previous=0;
        for(Integer difficulty:score.keySet())
            if(prefs.contains(storedPrefix+difficulty+":lead"))previous++;
        String warning=previous>0
            ?"この曲に保存済みの主旋律譜面が"+previous+
              "段階あります。今回の譜面で置き換えます。\n\n"
            :"";
        showGameDialog(new AlertDialog.Builder(this)
            .setTitle("メロディー譜面を読み込む")
            .setMessage(warning+"一致する音源を確認しました。"+
                keys+"鍵用の6段階の譜面を保存します。\n"+
                "元のMP3・動画には変更を加えません。")
            .setNegativeButton("キャンセル",null)
            .setPositiveButton("6段階を読み込む",(d,w)->{
                SharedPreferences.Editor edit=prefs.edit();
                for(Map.Entry<Integer,EditableChart> note:score.entrySet())
                    edit.putString(storedPrefix+note.getKey()+":lead",
                        note.getValue().encode());
                edit.putBoolean("importedMelodyOnly",true);
                if(!edit.commit()){
                    Toast.makeText(this,"譜面を保存できませんでした。",
                        Toast.LENGTH_LONG).show();return;
                }
                importedMelodyOnly=true;
                importedEdits=new EditableChart[ImportedChartBuilder.NAMES.length];
                Toast.makeText(this,"メロディー譜面6段階を読み込みました。",
                    Toast.LENGTH_LONG).show();
                chooseImportedDifficulty();
            }));
    }

    private String fileLabel(Uri uri) {
        String label="取り込んだ曲";
        try(Cursor c=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)) {
            if(c!=null && c.moveToFirst())label=c.getString(0);
        } catch(Exception ignored) {}
        return label==null || label.isEmpty()?"取り込んだ曲":label;
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if(request==EXPORT_BACKUP){
            if(result==RESULT_OK && data!=null && data.getData()!=null)
                saveBackup(data.getData());
            return;
        }
        if(request==IMPORT_BACKUP){
            if(result==RESULT_OK && data!=null && data.getData()!=null)
                restoreBackup(data.getData());
            return;
        }
        if(request==PICK_MELODY_PACK){
            if(result==RESULT_OK && data!=null && data.getData()!=null)
                importMelodyPack(data.getData());
            return;
        }
        if(request==PICK_BACKGROUND){
            if(result==RESULT_OK && data!=null && data.getData()!=null)
                importBackground(data.getData());
            return;
        }
        if(request==PICK_LAYER_PACK){
            if(result==RESULT_OK && data!=null && data.getData()!=null)
                importLayerPack(data.getData());
            return;
        }
        if(request!=PICK_MEDIA || result!=RESULT_OK || data==null || data.getData()==null)return;
        Uri uri=data.getData();
        String label=fileLabel(uri);
        ProgressDialog dialog=new ProgressDialog(this);
        dialog.setIndeterminate(true);
        // A fresh session invalidates every queued or cancelled older import.
        final long session=++importSession;
        dialog.setCancelable(false);
        dialog.setButton(ProgressDialog.BUTTON_NEGATIVE,"キャンセル",(d,w)->{importSession++;});
        dialog.setMessage("ファイルを読み込んでいます…");
        dialog.show();
        importWorker.execute(()->{
            File staged=null;
            try {
                try(Cursor meta=getContentResolver().query(uri,
                        new String[]{OpenableColumns.SIZE},null,null,null)){
                    if(meta!=null&&meta.moveToFirst()&&!meta.isNull(0)){
                        String limit=MediaImportPolicy.checkSize(meta.getLong(0));
                        if(limit!=null)throw new IOException(limit);
                    }
                }catch(IllegalArgumentException ignored){
                    // Document provider may not know the file size.
                }
                String suffix=label.toLowerCase(Locale.ROOT).endsWith(".mp3")?".mp3":
                    label.toLowerCase(Locale.ROOT).endsWith(".wav")?".wav":
                    label.toLowerCase(Locale.ROOT).endsWith(".m4a")?".m4a":
                    label.toLowerCase(Locale.ROOT).endsWith(".webm")?".webm":
                    label.toLowerCase(Locale.ROOT).endsWith(".mkv")?".mkv":
                    label.toLowerCase(Locale.ROOT).endsWith(".mov")?".mov":".mp4";
                staged=new File(getCacheDir(),"pianopulse-import-"+System.nanoTime()+suffix);
                MessageDigest digest=MessageDigest.getInstance("SHA-256");
                try(InputStream in=getContentResolver().openInputStream(uri);
                    OutputStream out=new BufferedOutputStream(new FileOutputStream(staged))) {
                    if(in==null)throw new IOException("ファイルを開けません。");
                    byte[] buffer=new byte[128*1024];
                    long length=0;int n;
                    while((n=in.read(buffer))!=-1) {
                        length+=n;
                        String sizeError=MediaImportPolicy.checkSize(length);
                        if(sizeError!=null)throw new IOException(sizeError);
                        if(session!=importSession)throw new java.util.concurrent.CancellationException();
                        out.write(buffer,0,n);
                        digest.update(buffer,0,n);
                    }
                }
                if(session!=importSession)throw new java.util.concurrent.CancellationException();
                final MediaTrackProbe.Result inspected=MediaTrackProbe.inspect(staged);
                runOnUiThread(()->{
                    if(session==importSession&&dialog.isShowing())
                        dialog.setMessage("音声トラック確認済み（"+
                            inspected.audioMime+"）\n音声を解析しています…");
                });
                StringBuilder hash=new StringBuilder(64);
                for(byte b:digest.digest())
                    hash.append(String.format(Locale.US,"%02x",b&0xff));
                final String mediaHash=hash.toString();
                if(session!=importSession)throw new java.util.concurrent.CancellationException();
                AudioPitchAnalyzer.Result analyzed=AudioPitchAnalyzer.analyze(staged,
                    stage->runOnUiThread(()->{if(session==importSession&&dialog.isShowing())dialog.setMessage(stage);}),
                    ()->session!=importSession);
                if(session!=importSession)throw new java.util.concurrent.CancellationException();
                final File ready=staged;
                runOnUiThread(()->{
                    dialog.dismiss();
                    if(session!=importSession){ready.delete();return;}
                    closeSoundtrack();
                    if(importedFile!=null && !importedFile.equals(ready))importedFile.delete();
                    importedFile=ready;
                    importedTitle=label;
                    importedPitches=analyzed.pitches;
                    importedDuration=analyzed.durationMs;
                    importedBpm=analyzed.bpm;
                    importedMelodyTracked=analyzed.melodyTracked;
                    importedSourcePeak=analyzed.sourcePeak;
                    importedSourceRms=analyzed.sourceRms;
                    importedWaveform=analyzed.waveform;
                    importedHash=mediaHash;
                    importedEdits=new EditableChart[ImportedChartBuilder.NAMES.length];
                    chooseImportedDifficulty();
                });
            } catch(Exception error) {
                if(staged!=null)staged.delete();
                final boolean cancelled=session!=importSession || error instanceof java.util.concurrent.CancellationException;
                final String message=MediaImportPolicy.explain(error);
                runOnUiThread(()->{
                    dialog.dismiss();
                    if(cancelled)return;
                    new AlertDialog.Builder(this).setTitle("取り込みを完了できませんでした")
                        .setMessage(message+"\n\n音声入りMP4（AAC）やMP3で試してください。")
                        .setPositiveButton("OK",null).show();
                });
            }
        });
    }
    private String editedKey(int difficulty) {
        return (game!=null && game.keyboardKeys==24?"edited-v3-24:":"edited-v2:")+
            importedHash+":"+difficulty+(importedMelodyOnly?":lead":"");
    }
    private boolean hasSavedEdits(int difficulty){
        return !importedHash.isEmpty() && getSharedPreferences("pulse",MODE_PRIVATE)
            .contains(editedKey(difficulty));
    }
    private EditableChart getEdits(int difficulty){
        if(!ImportedChartBuilder.valid(difficulty))
            throw new IllegalArgumentException("不正な難易度です。");
        if(importedEdits[difficulty]!=null)return importedEdits[difficulty];
        EditableChart chart=null;
        String stored=getSharedPreferences("pulse",MODE_PRIVATE)
            .getString(editedKey(difficulty),null);
        if(stored!=null){
            try{chart=EditableChart.decode(stored,importedDuration,
                game==null?12:game.keyboardKeys);}
            catch(IllegalArgumentException ignored){
                Toast.makeText(this,"保存譜面を読み込めず自動生成版を使用します。",
                    Toast.LENGTH_LONG).show();
            }
        }
        if(chart==null)
            chart=EditableChart.generated(importedPitches,importedDuration,difficulty,
                game==null?12:game.keyboardKeys,importedWaveform,importedMelodyOnly);
        importedEdits[difficulty]=chart;
        return chart;
    }
    private void saveEdits(int difficulty){
        EditableChart chart=getEdits(difficulty);
        getSharedPreferences("pulse",MODE_PRIVATE).edit()
            .putString(editedKey(difficulty),chart.encode()).apply();
    }
    private void resetEdits(int difficulty){
        importedEdits[difficulty]=EditableChart.generated(
            importedPitches,importedDuration,difficulty,game.keyboardKeys,
            importedWaveform,importedMelodyOnly);
        getSharedPreferences("pulse",MODE_PRIVATE).edit()
            .remove(editedKey(difficulty)).apply();
    }
    private void playEdited(int difficulty){
        if(getEdits(difficulty).count()==0){
            Toast.makeText(this,"ノーツがありません。難易度を変更してください。",
                Toast.LENGTH_LONG).show();
            return;
        }
        game.importedDifficulty=difficulty;
        game.beginImported();
    }
    private void showEditor(int difficulty){
        EditableChart chart=getEdits(difficulty);
        if(chart.count()==0){
            Toast.makeText(this,"この難易度では譜面を作れません。",Toast.LENGTH_LONG).show();
            showPreview(difficulty);
            return;
        }
        new ChartEditorUi(this,chart,ImportedChartBuilder.NAMES[difficulty],
            importedWaveform,importedFile,()->saveEdits(difficulty),
            ()->playEdited(difficulty),
            ()->showPreview(difficulty),
            ()->new AlertDialog.Builder(this).setTitle("編集内容を破棄")
                .setMessage("この難易度の譜面を再生成します。保存済みの変更は消えます。")
                .setPositiveButton("再生成",(d,w)->{
                    resetEdits(difficulty);showPreview(difficulty);
                })
                .setNegativeButton("キャンセル",(d,w)->showEditor(difficulty))
.show()).showChooser();
    }
    private void showPreview(int difficulty){
        EditableChart chart=getEdits(difficulty);
        int holds=0,slides=0;
        for(EditableChart.Event n:chart.snapshot()){
            if(n.type==Chart.Note.HOLD)holds++;
            if(n.type==Chart.Note.SLIDE)slides++;
        }
        String label=ImportedChartBuilder.NAMES[difficulty];
        new AlertDialog.Builder(this).setTitle("譜面プレビュー / "+label)
            .setMessage(importedTitle+"\n"+
                "ノーツ数: "+chart.count()+" / HOLD: "+holds+" / SLIDE: "+slides+
                "\n曲の長さ: "+String.format(Locale.US,"%.1f",importedDuration/1000.0)+"秒"+
                (hasSavedEdits(difficulty)?"\n編集済み譜面を使用":"\n自動生成譜面を使用")+
                (importedMelodyOnly?"\n主旋律だけ：ON":"\n主旋律だけ：OFF")+
                (importedMelodyTracked?"\n主旋律優先の音階解析を使用":"\n従来方式で音階解析")+
                "\n\n音階・長さは推定です。間違った箇所は編集できます。")
            .setPositiveButton("演奏開始",(d,w)->playEdited(difficulty))
            .setNeutralButton("ノーツを編集",(d,w)->showEditor(difficulty))
            .setNegativeButton("難易度を変更",(d,w)->chooseImportedDifficulty())
            .show();
    }
    private int difficultyDp(float size) {
        return Math.round(size * getResources().getDisplayMetrics().density);
    }

    /** Large, accessible difficulty buttons for landscape tablets. */
    private void chooseImportedDifficulty() {
        if (importedPitches==null || importedPitches.isEmpty() || importedFile==null) {
            Toast.makeText(this,"まず曲を取り込んでください。",Toast.LENGTH_LONG).show();
            return;
        }
        LinearLayout content=new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(difficultyDp(20),difficultyDp(12),
            difficultyDp(20),difficultyDp(12));

        TextView song=new TextView(this);
        song.setText(importedTitle);
        song.setTextSize(18);
        song.setTextColor(0xfff4eee0);
        song.setMaxLines(2);
        song.setEllipsize(TextUtils.TruncateAt.END);
        content.addView(song);

        TextView intro=new TextView(this);
        intro.setText("解析完了  /  "+String.format(Locale.JAPAN,"%.1f秒",
            importedDuration/1000.0)+"  /  "+
            (game==null?24:game.keyboardKeys)+"鍵\n"+
            "STARTからHARDまで6段階。まずはBEGINNERがおすすめ。\n"+
            "難易度を選ぶと譜面プレビューに進みます。");
        intro.setTextSize(13);
        intro.setTextColor(0xffc6d1d7);
        intro.setLineSpacing(difficultyDp(3),1f);
        LinearLayout.LayoutParams introParams=new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT);
        introParams.topMargin=difficultyDp(8);
        introParams.bottomMargin=difficultyDp(15);
        content.addView(intro,introParams);

        final AlertDialog picker=new AlertDialog.Builder(this)
            .setTitle("難易度を選ぶ / 6段階")
            .setView(content)
            .setNegativeButton("閉じる",null)
            .create();
        CheckBox leadOnly=new CheckBox(this);
        leadOnly.setText("主旋律だけを弾く（伴奏のノーツを除外）");
        leadOnly.setTextColor(0xffe6dac0);
        leadOnly.setChecked(importedMelodyOnly);
        leadOnly.setOnCheckedChangeListener((button,checked)->{
            if(importedMelodyOnly==checked)return;
            importedMelodyOnly=checked;
            getSharedPreferences("pulse",MODE_PRIVATE).edit()
                .putBoolean("importedMelodyOnly",checked).apply();
            // Keep saved edits in separate namespaces per selection mode.
            importedEdits=new EditableChart[ImportedChartBuilder.NAMES.length];
            picker.dismiss();chooseImportedDifficulty();
        });
        content.addView(leadOnly);
        Button openScore=new Button(this);
        openScore.setText("外部のメロディー譜面ZIPを読み込む");
        openScore.setAllCaps(false);
        openScore.setTextSize(13);
        openScore.setOnClickListener(v->{
            picker.dismiss();
            pickMelodyPack();
        });
        content.addView(openScore,new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,difficultyDp(43)));
        final String[] hints={"1音ずつ","初心者向け","少なめ",
            "標準","標準より多め","たくさん"};
        final int[] outlines={0xff88d3b9,0xff82d8cf,0xff78c5d6,
            0xffdbd19a,0xffb6a7df,0xff9c8ccc};
        boolean anyNotes=false;
        for(int rowIndex=0;rowIndex<2;rowIndex++){
            LinearLayout choices=new LinearLayout(this);
            choices.setOrientation(LinearLayout.HORIZONTAL);
            for(int col=0;col<3;col++){
                int index=rowIndex*3+col;
                final int difficulty=ImportedChartBuilder.ORDER[index];
                int count=getEdits(difficulty).count();
                boolean edited=hasSavedEdits(difficulty);
                Button button=new Button(this);
                button.setAllCaps(false);
                button.setGravity(Gravity.CENTER);
                button.setText(ImportedChartBuilder.NAMES[difficulty]+"\n"+
                    hints[index]+"\n"+
                    (count==0?"ノーツなし":count+" ノーツ")+
                    (edited?" / 編集済":""));
                button.setContentDescription("レベル"+(index+1)+"、"+
                    ImportedChartBuilder.NAMES[difficulty]+"、"+
                    hints[index]+"、"+(count==0?"ノーツなし、選べません":
                    count+"ノーツ、タップで譜面を確認")+
                    (edited?"、編集済み":""));
                button.setTextSize(14);
                button.setTextColor(0xfff4eee7);
                button.setLineSpacing(difficultyDp(1),1f);
                button.setPadding(difficultyDp(3),difficultyDp(5),
                    difficultyDp(3),difficultyDp(5));
                GradientDrawable background=new GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{0xff293e53,0xff142639});
                background.setCornerRadius(difficultyDp(12));
                background.setStroke(difficultyDp(
                    difficulty==ImportedChartBuilder.BEGINNER?3:2),
                    outlines[index]);
                button.setBackground(new RippleDrawable(
                    ColorStateList.valueOf(0x55ffffff),background,null));
                button.setEnabled(count>0);
                if(count==0)button.setAlpha(.45f);
                else anyNotes=true;
                button.setOnClickListener(view->{
                    picker.dismiss();
                    showPreview(difficulty);
                });
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(
                    0,difficultyDp(91),1f);
                lp.setMargins(difficultyDp(4),difficultyDp(3),
                    difficultyDp(4),difficultyDp(3));
                choices.addView(button,lp);
            }
            content.addView(choices);
        }
        TextView footer=new TextView(this);
        footer.setText(anyNotes
            ?"主旋律のみON：伴奏・和音をノーツから除外。\n"+
             "自動採譜のため、違う音は譜面エディタで修正できます。"
            :"この設定では音階不足です。主旋律だけをOFFにして従来譜面を確認してください。");
        footer.setTextSize(12);
        footer.setTextColor(0xffbdc6cd);
        footer.setGravity(Gravity.CENTER);
        footer.setLineSpacing(difficultyDp(3),1f);
        LinearLayout.LayoutParams footerParams=new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT);
        footerParams.topMargin=difficultyDp(14);
        content.addView(footer,footerParams);
        picker.show();
        styleGameDialog(picker);
    }
    /**
     * Consistent moonlit dialog window for game-owned menus. Native Android
     * document picker remains untouched for accessibility and file security.
     */
    private void styleGameDialog(AlertDialog dialog){
        if(dialog==null)return;
        android.view.Window window=dialog.getWindow();
        if(window==null)return;
        GradientDrawable background=new GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{0xff22384b,0xff0c1c2e});
        background.setCornerRadius(difficultyDp(18));
        background.setStroke(difficultyDp(1),0xff9cbea9);
        window.setBackgroundDrawable(background);
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        WindowManager.LayoutParams attrs=window.getAttributes();
        attrs.dimAmount=.72f;
        window.setAttributes(attrs);
        int screen=getResources().getDisplayMetrics().widthPixels;
        window.setLayout(Math.min(Math.round(screen*.90f),difficultyDp(950)),
            WindowManager.LayoutParams.WRAP_CONTENT);
        int titleId=getResources().getIdentifier("alertTitle","id","android");
        TextView title=window.findViewById(titleId);
        if(title!=null){
            title.setTextColor(0xfff1e7cc);
            title.setTextSize(19);
        }
        for(int id:new int[]{android.R.id.button1,android.R.id.button2,
                             android.R.id.button3}){
            Button button=window.findViewById(id);
            if(button==null)continue;
            button.setAllCaps(false);
            button.setTextColor(0xffe6e9dc);
            button.setMinHeight(difficultyDp(48));
        }
    }
    private AlertDialog showGameDialog(AlertDialog.Builder builder){
        AlertDialog dialog=builder.create();
        dialog.show();
        styleGameDialog(dialog);
        return dialog;
    }
    private void importOrReplay(){
        if(importedFile==null || importedPitches==null){
            pickSongFile();return;
        }
        showGameDialog(new AlertDialog.Builder(this)
            .setTitle("音声・動画を取り込む")
            .setItems(new String[]{"新しい曲を選ぶ","前回の曲で遊ぶ",
                "外部メロディー譜面ZIPを読み込む"},
                (dialog,index)->{
                    if(index==0)pickSongFile();
                    else if(index==1)chooseImportedDifficulty();
                    else pickMelodyPack();
                }).setNegativeButton("キャンセル",null));
    }


    /** An original piece with a hand-authored score and separate recorded bed. */
    private boolean ensureFlagshipSong(){
        if(flagshipSong!=null)return true;
        try(InputStream input=getAssets().open(FlagshipSong.ASSET)){
            flagshipSong=FlagshipSong.load(input);
            return true;
        }catch(Exception error){
            Toast.makeText(this,"オリジナル曲の譜面を開けません: "+
                error.getMessage(),Toast.LENGTH_LONG).show();
            return false;
        }
    }

    private void chooseFlagshipDifficulty(){
        if(!ensureFlagshipSong())return;
        LinearLayout content=new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(difficultyDp(16),difficultyDp(12),
            difficultyDp(16),difficultyDp(10));
        TextView hint=new TextView(this);
        hint.setText("月湖の余韻  /  88 BPM\n"+
            "静かな導入から、水面に光が満ちていくオリジナル曲。\n"+
            "録音ピアノによる伴奏に合わせてメロディーを演奏します。");
        hint.setTextSize(14);
        hint.setTextColor(0xffe6e8e3);
        hint.setLineSpacing(difficultyDp(4),1);
        content.addView(hint);
        LinearLayout row=new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        final AlertDialog dialog=new AlertDialog.Builder(this)
            .setTitle("看板曲の難易度を選ぶ")
            .setView(content)
            .setNeutralButton("小節から練習",(d,w)->chooseFlagshipPracticePicker())
            .setNegativeButton("閉じる",null).create();
        final String[] levels={"EASY\n旋律をゆっくり",
            "NORMAL\n原曲のフレーズ","HARD\n装飾音・和音"};
        final int[] accents={0xff82cbc2,0xffdfc48a,0xffae9dd3};
        for(int i=0;i<3;i++){
            final int selected=i;
            Button button=new Button(this);
            button.setAllCaps(false);
            button.setText(levels[i]);
            button.setContentDescription(ImportedChartBuilder.NAMES[i]+
                "を選んで月湖の余韻を演奏");
            button.setTextSize(15);
            button.setTextColor(0xfff4f2eb);
            button.setGravity(Gravity.CENTER);
            GradientDrawable surface=new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xff273f51,0xff182b3c});
            surface.setCornerRadius(difficultyDp(13));
            surface.setStroke(difficultyDp(i==1?3:2),accents[i]);
            button.setBackground(new RippleDrawable(
                ColorStateList.valueOf(0x44ffffff),surface,null));
            button.setOnClickListener(v->{
                dialog.dismiss();
                if(game!=null){
                    game.flagshipDifficulty=selected;
                    game.prefs.edit().putInt("flagshipDifficulty",selected).apply();
                    game.begin(FlagshipSong.SONG_ID);
                }
            });
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(
                0,difficultyDp(104),1f);
            lp.setMargins(difficultyDp(4),difficultyDp(16),
                difficultyDp(4),difficultyDp(2));
            row.addView(button,lp);
        }
        content.addView(row);
        dialog.show();
        styleGameDialog(dialog);
        if(dialog.getWindow()!=null){
            int width=getResources().getDisplayMetrics().widthPixels;
            dialog.getWindow().setLayout(
                Math.min((int)(width*.90f),difficultyDp(890)),
                WindowManager.LayoutParams.WRAP_CONTENT);
        }
    }


    /** An authored rehearsal only: no imported-video seek assumptions. */
    private void chooseFlagshipPracticePicker(){
        if(game==null || !ensureFlagshipSong())return;
        LinearLayout content=new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(difficultyDp(22),difficultyDp(10),
            difficultyDp(22),difficultyDp(8));
        int last=game.prefs.getInt("worstbar-"+game.flagshipBestKey(),0);
        int misses=game.prefs.getInt("worstcount-"+game.flagshipBestKey(),0);
        TextView context=new TextView(this);
        context.setText("好きな小節から専用伴奏と同期して練習します。\n"+
            (misses>0?"前回の苦手区間：第"+(last+1)+"小節  /  MISS "+misses+
                "回\n":"")+
            "このモードの点数は通常プレイのベストに加算されません。");
        context.setTextSize(14);
        context.setTextColor(0xffe4e7dd);
        content.addView(context);
        LinearLayout selector=new LinearLayout(this);
        selector.setGravity(Gravity.CENTER);
        NumberPicker from=new NumberPicker(this);
        from.setMinValue(1);from.setMaxValue(FlagshipSong.BARS);
        from.setWrapSelectorWheel(false);
        from.setValue(Math.max(1,Math.min(16,last+1)));
        from.setContentDescription("練習開始小節");
        selector.addView(from,new LinearLayout.LayoutParams(
            0,difficultyDp(160),1f));
        NumberPicker length=new NumberPicker(this);
        length.setMinValue(1);length.setMaxValue(4);
        length.setValue(4);
        length.setWrapSelectorWheel(false);
        length.setContentDescription("練習する小節数");
        selector.addView(length,new LinearLayout.LayoutParams(
            0,difficultyDp(160),1f));
        content.addView(selector);
        TextView names=new TextView(this);
        names.setText("左：開始小節（1〜16）   /   右：練習する小節数（1〜4）");
        names.setTextColor(0xffb9c4ca);
        names.setTextSize(12);
        names.setGravity(Gravity.CENTER);
        content.addView(names);
        TextView tempoTitle=new TextView(this);
        tempoTitle.setText("練習速度  /  音程は変わりません");
        tempoTitle.setTextSize(14);
        tempoTitle.setTextColor(0xfff0e0b7);
        LinearLayout.LayoutParams titleParams=new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT);
        titleParams.topMargin=difficultyDp(12);
        content.addView(tempoTitle,titleParams);
        final int[] selectedTempo={PracticeTempo.normalize(
            game.prefs.getInt("practiceTempo",PracticeTempo.ORIGINAL))};
        final Button[] tempoButtons=new Button[PracticeTempo.OPTIONS.length];
        LinearLayout tempoRow=new LinearLayout(this);
        tempoRow.setOrientation(LinearLayout.HORIZONTAL);
        for(int j=0;j<PracticeTempo.OPTIONS.length;j++){
            final int option=PracticeTempo.OPTIONS[j];
            Button choice=new Button(this);
            choice.setAllCaps(false);
            choice.setText(PracticeTempo.label(option));
            choice.setTextSize(13);
            choice.setContentDescription(option+"パーセントの練習速度");
            choice.setOnClickListener(v->{
                selectedTempo[0]=option;
                for(int k=0;k<tempoButtons.length;k++){
                    Button current=tempoButtons[k];
                    if(current==null)continue;
                    boolean selected=PracticeTempo.OPTIONS[k]==option;
                    GradientDrawable background=new GradientDrawable();
                    background.setColor(selected?0xffa5d6cb:0xff273b50);
                    background.setCornerRadius(difficultyDp(10));
                    background.setStroke(difficultyDp(selected?2:1),
                        selected?0xfff3deb1:0xff7b91a0);
                    current.setBackground(background);
                    current.setAlpha(selected?1f:.82f);
                    current.setTextColor(selected?0xff162e3c:0xffecf0ea);
                }
            });
            tempoButtons[j]=choice;
            LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(
                0,difficultyDp(54),1f);
            cp.setMargins(difficultyDp(3),difficultyDp(5),
                difficultyDp(3),difficultyDp(4));
            tempoRow.addView(choice,cp);
        }
        content.addView(tempoRow);
        for(int j=0;j<tempoButtons.length;j++)
            if(PracticeTempo.OPTIONS[j]==selectedTempo[0]){
                tempoButtons[j].performClick();break;
            }
        CheckBox loop=new CheckBox(this);
        loop.setText("同じ区間を繰り返す（リピート練習）");
        loop.setTextColor(0xffecdec1);
        loop.setChecked(false);
        content.addView(loop);
        showGameDialog(new AlertDialog.Builder(this)
            .setTitle("月湖の余韻  /  区間練習")
            .setView(content)
            .setPositiveButton("練習開始",(d,w)->{
                int begin=from.getValue()-1;
                int end=Math.min(FlagshipSong.BARS,begin+length.getValue());
                game.practiceTempoPercent=selectedTempo[0];
                 game.prefs.edit().putInt("practiceTempo",selectedTempo[0]).apply();
                 game.beginFlagshipPractice(begin,end,loop.isChecked());
            })
            .setNegativeButton("キャンセル",null));
    }

    /** Android MediaPlayer plays the author's original licensed-piano backing. */

    /** Two independent, persistent track and piano volume faders. */
    private void showAudioBalanceDialog(){
        if(game==null)return;
        final SharedPreferences settings=getSharedPreferences("pulse",MODE_PRIVATE);
        LinearLayout panel=new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(difficultyDp(22),difficultyDp(13),
            difficultyDp(22),difficultyDp(8));
        TextView info=new TextView(this);
        info.setText("演奏中に聴こえる鍵盤と伴奏のバランスを調整できます。");
        info.setTextSize(14);
        info.setTextColor(0xffdae4dc);
        panel.addView(info);
        String[] names={"鍵盤・ピアノ音","伴奏・取り込んだ曲"};
        int[] values={game.pianoPercent,game.backingPercent};
        for(int index=0;index<2;index++){
            final int which=index;
            TextView label=new TextView(this);
            label.setText(names[index]+"  "+values[index]+"%");
            label.setTextSize(16);
            label.setTextColor(0xfff1dab2);
            LinearLayout.LayoutParams labelParams=new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
            labelParams.topMargin=difficultyDp(20);
            panel.addView(label,labelParams);
            SeekBar slider=new SeekBar(this);
            slider.setMax(100);
            slider.setProgress(values[index]);
            slider.setContentDescription(names[index]+"の音量");
            slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
                @Override public void onProgressChanged(SeekBar b,int progress,
                                                        boolean fromUser){
                    if(!fromUser)return;
                    int n=AudioBalance.clamp(progress);
                    label.setText(names[which]+"  "+n+"%");
                    if(which==0){
                        game.pianoPercent=n;
                        settings.edit().putInt("pianoPercent",n).apply();
                    }else{
                        game.backingPercent=n;
                        settings.edit().putInt("backingPercent",n).apply();
                        if(soundtrack!=null){
                            if(game.song==3)game.updateImportedMix(true);
                            else {
                                float gain=AudioBalance.mediaGain(n,
                                    game.song==FlagshipSong.SONG_ID);
                                try{soundtrack.setVolume(gain,gain);}
                                catch(IllegalStateException ignored){}
                            }
                        }
                    }
                }
                @Override public void onStartTrackingTouch(SeekBar bar){}
                @Override public void onStopTrackingTouch(SeekBar bar){}
            });
            panel.addView(slider);
        }
        if(game.song==3){
            CheckBox normalize=new CheckBox(this);
            normalize.setText("取り込んだ曲を自動で音量補正（対応端末）");
            normalize.setTextColor(0xffe8e6d8);
            normalize.setChecked(importedAutoVolume);
            normalize.setOnCheckedChangeListener((button,enabled)->{
                importedAutoVolume=enabled;
                settings.edit().putBoolean("importedAutoVolume",enabled).apply();
                updateImportedBoost();
            });
            panel.addView(normalize);
        }
        CheckBox modeToggle=new CheckBox(this);
        modeToggle.setText("リズム重視：判定外の打鍵音を控えめにする");
        modeToggle.setTextColor(0xffe8e6d8);
        modeToggle.setChecked(game.rhythmSoundMode);
        modeToggle.setOnCheckedChangeListener((button,enabled)->{
            game.rhythmSoundMode=enabled;
            settings.edit().putBoolean("rhythmSoundMode",enabled).apply();
        });
        panel.addView(modeToggle);
        if(game.song==3){
            CheckBox toggle=new CheckBox(this);
            toggle.setText("動画・音声の演奏感UP：押したピアノ音を強調");
            toggle.setTextColor(0xffe7d6ad);
            toggle.setChecked(game.importedPerformanceMode);
            toggle.setOnCheckedChangeListener((button,enabled)->{
                game.importedPerformanceMode=enabled;
                settings.edit().putBoolean("importedPerformanceMode",enabled).apply();
                game.updateImportedMix(true);
            });
            panel.addView(toggle);
        }
        TextView note=new TextView(this);
        note.setText("リズム重視ON：判定外の打鍵音を約27%に抑える\n"+
            (game.song==3?
             "演奏感UP：押したピアノ音を強調しすぎず調整。\n"+
             "取り込んだ曲は100%の音量で再生できます。\n":"")+
            "押した鍵盤の実際の音階が鳴ります。");
        note.setTextColor(0xffb7c9c7);
        note.setTextSize(12);
        panel.addView(note);
        showGameDialog(new AlertDialog.Builder(this).setTitle("音量・演奏モード")
            .setView(panel).setPositiveButton("閉じる",null));
    }

    private boolean prepareFlagshipSoundtrack(){
        closeSoundtrack();
        try(AssetFileDescriptor fd=getAssets().openFd(FlagshipSong.SOUNDTRACK)){
            soundtrack=new MediaPlayer();
            soundtrack.setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
            soundtrack.setDataSource(fd.getFileDescriptor(),
                fd.getStartOffset(),fd.getLength());
            float gain=AudioBalance.mediaGain(
                game==null?100:game.backingPercent,true);
            soundtrack.setVolume(gain,gain);
            soundtrack.setOnCompletionListener(mp->{
                soundtrackCompleted=true;
                completionUptime=SystemClock.uptimeMillis();
                completionChartTime=Chart.LEAD+Math.max(mp.getDuration(),
                    mp.getCurrentPosition());
                if(game!=null)game.invalidate();
            });
            soundtrack.setOnErrorListener((mp,what,extra)->{
                soundtrackFailed=true;
                Toast.makeText(this,
                    "専用伴奏の再生に失敗しました。演奏音のみで続行します。",
                    Toast.LENGTH_LONG).show();
                return true;
            });
            soundtrack.prepare();
            soundtrackFailed=false;
            videoTrack=false;videoFrameReady=false;
            return true;
        }catch(Exception error){
            closeSoundtrack();
            Toast.makeText(this,"専用伴奏を開けません: "+
                error.getMessage(),Toast.LENGTH_LONG).show();
            return false;
        }
    }

    private void closeImportedBoost(){
        if(importedBoost!=null){
            try{importedBoost.setEnabled(false);}
            catch(RuntimeException ignored){}
            try{importedBoost.release();}
            catch(RuntimeException ignored){}
            importedBoost=null;
        }
    }
    private void updateImportedBoost(){
        closeImportedBoost();
        if(soundtrack==null||!importedAutoVolume)return;
        int gain=SourceLoudness.gainMillibels(
            importedSourcePeak,importedSourceRms);
        if(gain<80)return;
        try{
            importedBoost=new android.media.audiofx.LoudnessEnhancer(
                soundtrack.getAudioSessionId());
            importedBoost.setTargetGain(gain);
            importedBoost.setEnabled(true);
        }catch(RuntimeException unavailable){
            closeImportedBoost();
            android.util.Log.w("PianoPulseAudio",
                "Imported loudness correction unsupported",unavailable);
        }
    }
    private void closeSoundtrack() {
        closeImportedBoost();
        if(soundtrack!=null) {
            try{soundtrack.stop();}catch(Exception ignored){}
            soundtrack.release();soundtrack=null;
        }
        soundtrackStarted=false;soundtrackFailed=false;
        soundtrackCompleted=false;completionChartTime=0;completionUptime=0;
        videoTrack=false;videoFrameReady=false;videoSurfaceAttached=false;
        videoWidth=0;videoHeight=0;
        if(videoTexture!=null)videoTexture.setVisibility(View.GONE);
        if(game!=null)game.invalidate();
    }
    private boolean prepareSoundtrack() {
        closeSoundtrack();
        if(importedFile==null)return false;
        try{
            soundtrack=new MediaPlayer();
            soundtrack.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
            soundtrack.setDataSource(importedFile.getAbsolutePath());
            soundtrack.setOnInfoListener((mp,what,extra)->{
                if(what==MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START){
                    videoWidth=mp.getVideoWidth();videoHeight=mp.getVideoHeight();
                    fitVideoToScreen();
                    videoFrameReady=true;
                    if(game!=null)game.invalidate();
                    return true;
                }
                return false;
            });
            soundtrack.setOnVideoSizeChangedListener((mp,width,height)->{
                videoWidth=width;videoHeight=height;fitVideoToScreen();
            });
            soundtrack.setOnCompletionListener(mp->{
                soundtrackCompleted=true;
                completionUptime=SystemClock.uptimeMillis();
                completionChartTime=Chart.LEAD+Math.max(0,
                    Math.max(mp.getDuration(),mp.getCurrentPosition()));
                if(game!=null)game.invalidate();
            });
            soundtrack.setOnErrorListener((mp,what,extra)->{
                soundtrackFailed=true;videoFrameReady=false;
                if(game!=null)game.invalidate();
                Toast.makeText(this,"メディアの再生に失敗しました。背景は静止画に切り替えます。",
                    Toast.LENGTH_LONG).show();
                return true;
            });
            soundtrack.prepare();
            float gain=ImportedPerformanceMix.mediaGain(
                game==null?100:game.backingPercent,
                game==null||game.importedPerformanceMode,-1L);
            soundtrack.setVolume(gain,gain);
            updateImportedBoost();
            videoWidth=soundtrack.getVideoWidth();
            videoHeight=soundtrack.getVideoHeight();
            soundtrackFailed=false;
            videoTrack=game!=null && game.videoEnabled && containsVideo(importedFile);
            videoSurfaceAttached=false;videoFrameReady=false;
            if(videoTexture!=null){
                videoTexture.setVisibility(videoTrack?View.VISIBLE:View.GONE);
                if(videoTrack)videoTexture.post(this::videoSurface);
            }
            return true;
        }catch(Exception error){
            closeSoundtrack();
            Toast.makeText(this,"音声再生に失敗: "+error.getMessage(),Toast.LENGTH_LONG).show();
            return false;
        }
    }
    private void applyImmersiveGameLayout(){
        // Gameplay needs the entire 16:10 surface; Android system bars must
        // never reserve playable rows or steal the lowest piano key tips.
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,
            WindowManager.LayoutParams.FLAG_FULLSCREEN);
        getWindow().getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY |
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION |
            View.SYSTEM_UI_FLAG_FULLSCREEN |
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION |
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN |
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }
    @Override public void onWindowFocusChanged(boolean hasFocus){
        super.onWindowFocusChanged(hasFocus);
        if(hasFocus)applyImmersiveGameLayout();
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        importedMelodyOnly=getSharedPreferences("pulse",MODE_PRIVATE)
            .getBoolean("importedMelodyOnly",true);
        importedAutoVolume=getSharedPreferences("pulse",MODE_PRIVATE)
            .getBoolean("importedAutoVolume",true);
        applyImmersiveGameLayout();
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        FrameLayout layers=new FrameLayout(this);
        videoTexture=new TextureView(this);
        videoTexture.setVisibility(View.GONE);
        videoTexture.setSurfaceTextureListener(new TextureView.SurfaceTextureListener(){
            @Override public void onSurfaceTextureAvailable(SurfaceTexture st,int width,int height){
                videoSurface();
            }
            @Override public void onSurfaceTextureSizeChanged(SurfaceTexture st,int width,int height){
                fitVideoToScreen();
            }
            @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture st){
                videoFrameReady=false;videoSurfaceAttached=false;
                if(soundtrack!=null){
                    try{soundtrack.setSurface(null);}catch(Exception ignored){}
                }
                if(game!=null)game.invalidate();
                return true;
            }
            @Override public void onSurfaceTextureUpdated(SurfaceTexture st){
                // Some devices do not emit MEDIA_INFO_VIDEO_RENDERING_START.
                // A decoded TextureView frame is stronger evidence than a
                // timer and permits video to appear on those devices.
                if(videoTrack && videoSurfaceAttached && !videoFrameReady &&
                   game!=null && game.song==3 && soundtrackStarted){
                    videoFrameReady=true;
                    game.invalidate();
                }
            }
        });
        layers.addView(videoTexture,new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,FrameLayout.LayoutParams.MATCH_PARENT));
        game=new PulseView();
        layers.addView(game,new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(layers);
    }
    @Override protected void onPause() {
        if(game!=null){
            if(game.mode==6)game.leaveCalibration();
            else game.pause();
        }
        super.onPause();
    }
    @Override protected void onDestroy() {
        closeSoundtrack();importWorker.shutdownNow();
        if(game!=null)game.soundBank.release();
        super.onDestroy();
    }
    @Override public void onBackPressed() { if(game.mode!=0) game.back(); else super.onBackPressed(); }

    final class PulseView extends View {
        static final int BG=0xff111a29, PANEL=0xff1b293d, INK=0xffeff2f2, SUB=0xffaab6c9,
            MINT=0xff57e5ca, GOLD=0xffffce83, IVORY=0xfff5eddb, BLACK=0xff111a2a;
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        final StageRenderer stage=new StageRenderer(MainActivity.this);
        final StageHud hud=new StageHud(MainActivity.this);
        final FrameTimingStats frameTiming=new FrameTimingStats();
        final RenderQualityGate renderQuality=new RenderQualityGate();
        int observedFrameWindow;
        final Typeface header = Typeface.create("sans-serif-light", Typeface.NORMAL);
        final Typeface body = Typeface.create("sans-serif-medium", Typeface.NORMAL);
        final RectF tmp = new RectF();
        final RectF[] songButtons={new RectF(),new RectF(),new RectF(),new RectF()};
        final RectF importButton=new RectF();
        final RectF practice = new RectF(), pauseButton = new RectF(), primary = new RectF(),
            practiceButton=new RectF(),practiceResultButton=new RectF(),
            secondary = new RectF(), volumeButton=new RectF(),
            offsetMinus = new RectF(), offsetPlus = new RectF();
        final RectF settingsButton=new RectF(),settingsBack=new RectF(),
            fpsToggle=new RectF(),autoQualityToggle=new RectF();
        final RectF videoMinus=new RectF(),videoPlus=new RectF();
        final RectF keysMinus=new RectF(),keysPlus=new RectF();
        final RectF layoutMinus=new RectF(),layoutPlus=new RectF();
        final RectF customBackgroundButton=new RectF(),
            layerPackButton=new RectF(),resetBackgroundButton=new RectF(),
            backupSaveButton=new RectF(),backupRestoreButton=new RectF(),
            calibrationButton=new RectF(),calibrationAgain=new RectF(),
            calibrationApply=new RectF(),calibrationExit=new RectF();
        final RectF speedMinus=new RectF(),speedPlus=new RectF(),
            noteMinus=new RectF(),notePlus=new RectF(),
            pianoHeightMinus=new RectF(),pianoHeightPlus=new RectF(),
            effectMinus=new RectF(),effectPlus=new RectF(),
            dimMinus=new RectF(),dimPlus=new RectF();
        final SparseIntArray held = new SparseIntArray();
        final int[] active = new int[24];
        final long[] flash = new long[24];
        final PianoSoundBank soundBank;
        long lastAudioWarning=Long.MIN_VALUE/2;
        final SharedPreferences prefs = getSharedPreferences("pulse", MODE_PRIVATE);
        final float density=getResources().getDisplayMetrics().density;
        float dp=density;
         int mode; // 0 menu, 1 play, 2 practice, 3 result, 4 paused, 5 settings, 6 calibration
        AudioCalibration calibration;
        final Runnable calibrationTick=new Runnable(){
            @Override public void run(){
                if(mode!=6 || calibration==null || calibration.finished())return;
                calibration.pulse(SystemClock.uptimeMillis());
                if(soundBank.readyFor(9))play(9,.49f,1f);
                invalidate();
                if(!calibration.finished())
                    postDelayed(this,Math.max(0,
                        calibration.nextScheduled()-SystemClock.uptimeMillis()));
            }
        };
        int menuPressedSong=-1;
        int lastDrawnMode=-1;
        long screenRevealAt;
        int song, offset, nextBeat;
        int importedDifficulty=ImportedChartBuilder.BEGINNER;
        int flagshipDifficulty=ImportedChartBuilder.NORMAL;
        int pianoPercent=100,backingPercent=100;
        boolean rhythmSoundMode,importedPerformanceMode;
        long importedHitAt=-10000000L,lastImportedMixAt=-10000000L;
        float lastImportedMixGain=-1f;
        int previousBestScore=0;
        boolean currentFullCombo,currentAllPerfect,everFullCombo,everAllPerfect;
        int feedbackScoredType=Chart.Note.TAP;
        boolean practiceMode,practiceLoop,practiceSeekReady;
        int practiceStartBar,practiceEndBar,practiceRuns;
        int practiceTempoPercent=PracticeTempo.ORIGINAL;
        int practiceMisses;
        long practiceStartMs;
        int previousScore=-1;
        int worstBar=-1,worstBarMisses;
        int visualSpeed, effects, backgroundDim,noteSize,pianoHeight;
        int keyboardKeys;
        boolean stackedKeyboard,videoEnabled,showFps,autoQuality;
        long start, frozen, feedbackAt;
        float w,h,x0,y0,margin,fieldTop,line,keysBottom;
        int feedback;
        boolean requireNewTap;
        boolean newBest;
        Chart chart;

        PulseView() {
            super(MainActivity.this);
            setFocusable(true);
            setFocusableInTouchMode(true);
            setClickable(true);
            setContentDescription("PianoPulse 曲選択");
            soundBank=new PianoSoundBank(MainActivity.this);
            offset=StageSettings.offset(prefs.getInt("offset",0));
            visualSpeed=StageSettings.speed(prefs.getInt("visualSpeed",100));
            noteSize=StageSettings.noteSize(prefs.getInt("noteSize",100));
            pianoHeight=StageSettings.keyboardHeight(prefs.getInt("pianoHeight",100));
            effects=StageSettings.effect(prefs.getInt("effects",2));
            backgroundDim=StageSettings.dim(prefs.getInt("backgroundDim",40));
            videoEnabled=prefs.getBoolean("videoBackground",true);
            keyboardKeys=prefs.getInt("keyboardKeys",24)==24?24:12;
            stackedKeyboard=prefs.getBoolean("stackedKeyboard",false);
            showFps=prefs.getBoolean("showFps",false);
            autoQuality=prefs.getBoolean("autoQuality",true);
            pianoPercent=AudioBalance.clamp(prefs.getInt("pianoPercent",100));
            backingPercent=AudioBalance.clamp(prefs.getInt("backingPercent",100));
            rhythmSoundMode=prefs.getBoolean("rhythmSoundMode",false);
            importedPerformanceMode=prefs.getBoolean("importedPerformanceMode",true);
            flagshipDifficulty=prefs.getInt("flagshipDifficulty",ImportedChartBuilder.NORMAL);
            if(flagshipDifficulty<0||flagshipDifficulty>2)
                flagshipDifficulty=ImportedChartBuilder.NORMAL;
            practiceTempoPercent=PracticeTempo.normalize(
                prefs.getInt("practiceTempo",PracticeTempo.ORIGINAL));
            setOnApplyWindowInsetsListener((view,insets) -> {
                if(android.os.Build.VERSION.SDK_INT >= 30) {
                    android.graphics.Insets v=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                    setPadding(v.left,v.top,v.right,v.bottom);
                } else {
                    setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),
                        insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());
                }
                invalidate(); return insets;
            });
        }

        void play(int key,float volume,float rate) {
            if(soundBank.play(key,
                volume*AudioBalance.pianoGain(pianoPercent),rate))return;
            long now=SystemClock.uptimeMillis();
            if(now-lastAudioWarning>7000) {
                lastAudioWarning=now;
                AudioManager audio=(AudioManager)getSystemService(AUDIO_SERVICE);
                int volumeLevel=audio==null?-1:
                    audio.getStreamVolume(AudioManager.STREAM_MUSIC);
                String diagnostic=soundBank.status();
                android.util.Log.e("PianoPulseAudio",
                    "Silent piano play: "+diagnostic+" mediaVolume="+volumeLevel);
                Toast.makeText(MainActivity.this,volumeLevel==0
                    ?"メディア音量が0です。端末の音量を上げてください。"
                    :"ピアノ音を準備中です（"+diagnostic+"）。"+
                     "音量ボタンも確認してください。",
                    Toast.LENGTH_LONG).show();
            }
        }
        void clear() { held.clear(); java.util.Arrays.fill(active,0); java.util.Arrays.fill(flash,0); }
        void resetPerformance(){
            frameTiming.reset();
            renderQuality.reset();
            observedFrameWindow=0;
        }
        void reloadRestoredSettings(){
            offset=StageSettings.offset(prefs.getInt("offset",0));
            visualSpeed=StageSettings.speed(prefs.getInt("visualSpeed",100));
            noteSize=StageSettings.noteSize(prefs.getInt("noteSize",100));
            pianoHeight=StageSettings.keyboardHeight(prefs.getInt("pianoHeight",100));
            effects=StageSettings.effect(prefs.getInt("effects",2));
            backgroundDim=StageSettings.dim(prefs.getInt("backgroundDim",40));
            videoEnabled=prefs.getBoolean("videoBackground",true);
            keyboardKeys=prefs.getInt("keyboardKeys",24)==24?24:12;
            stackedKeyboard=prefs.getBoolean("stackedKeyboard",false);
            showFps=prefs.getBoolean("showFps",false);
            autoQuality=prefs.getBoolean("autoQuality",true);
            pianoPercent=AudioBalance.clamp(prefs.getInt("pianoPercent",100));
            backingPercent=AudioBalance.clamp(prefs.getInt("backingPercent",100));
            importedPerformanceMode=prefs.getBoolean("importedPerformanceMode",true);
            practiceTempoPercent=PracticeTempo.normalize(
                prefs.getInt("practiceTempo",PracticeTempo.ORIGINAL));
            resetPerformance();
            invalidate();
        }
        boolean lowDetail(){return autoQuality && renderQuality.reduced();}
        void updateImportedMix(boolean force){
            if(song!=3||soundtrack==null||soundtrackFailed)return;
            long now=SystemClock.uptimeMillis();
            if(!force && now-lastImportedMixAt<35)return;
            float target=ImportedPerformanceMix.mediaGain(backingPercent,
                importedPerformanceMode,now-importedHitAt);
            if(!force && Math.abs(target-lastImportedMixGain)<.005f)return;
            try{
                soundtrack.setVolume(target,target);
                lastImportedMixGain=target;
                lastImportedMixAt=now;
            }catch(IllegalStateException ignored){}
        }
        void silence() { soundBank.stopAll(); }
        void menu() {
            practiceMode=false;mediaSeeking=false;
            closeSoundtrack();silence();clear();mode=0;invalidate();
        }
        void back() {
            if(mode==6)leaveCalibration();
            else if(mode==1)pause();
            else menu();
        }
        void startCalibration(){
            if(!soundBank.readyFor(9)){
                Toast.makeText(MainActivity.this,
                    "ピアノ音の読み込み中です。もう一度お試しください。",
                    Toast.LENGTH_SHORT).show();
                return;
            }
            closeSoundtrack();silence();clear();
            removeCallbacks(calibrationTick);
            calibration=new AudioCalibration(SystemClock.uptimeMillis());
            mode=6;
            postDelayed(calibrationTick,Math.max(0,
                calibration.nextScheduled()-SystemClock.uptimeMillis()));
            invalidate();
        }
        void leaveCalibration(){
            removeCallbacks(calibrationTick);
            calibration=null;
            silence();
            mode=5;
            invalidate();
        }
        void pause() { if(mode==1){
            frozen=now();
            // A score in progress during a HOLD/SLIDE is rewound, not
            // declared a MISS. This permits an actual second attempt.
            if(chart!=null)frozen=chart.checkpointForPause(frozen);
            mode=4;
            clear();silence();
            if(soundtrack!=null && soundtrack.isPlaying())soundtrack.pause();
            invalidate();
        } else if(mode==2){clear();silence();invalidate();} }
        /**
         * Apply native time-stretch AFTER start(), otherwise some Android
         * MediaPlayer implementations auto-start before the count-in.
         */
        void applyPracticeTempoAfterStart(MediaPlayer player){
            if(!practiceMode||player==null||
                    practiceTempoPercent==PracticeTempo.ORIGINAL)return;
            try{
                player.setPlaybackParams(new PlaybackParams().allowDefaults()
                    .setSpeed(PracticeTempo.rate(practiceTempoPercent))
                    .setPitch(1f));
            }catch(RuntimeException failure){
                // Fallback must change the clock correction too.
                practiceTempoPercent=PracticeTempo.ORIGINAL;
                Toast.makeText(MainActivity.this,
                    "低速再生に非対応の端末です。原速で続行します。",
                    Toast.LENGTH_LONG).show();
            }
        }
        int scoredOffset(){
            return practiceMode?PracticeTempo.mediaOffset(offset,
                practiceTempoPercent):offset;
        }
        void resume() {
            clear();start=SystemClock.uptimeMillis()-frozen;mode=1;
            if((song==3 || song==FlagshipSong.SONG_ID) && soundtrack!=null
                    && soundtrackStarted && !soundtrackFailed){
                try{
                    soundtrackCompleted=false;
                    if(song==3)videoFrameReady=false;
                    mediaSeeking=true;
                    soundtrack.setOnSeekCompleteListener(mp->{
                        if(mediaSeeking&&mode==1){
                            try{
                                mp.start();
                                applyPracticeTempoAfterStart(mp);
                            }catch(IllegalStateException ex){
                                soundtrackFailed=true;
                            }
                            mediaSeeking=false;invalidate();
                        }
                    });
                    soundtrack.seekTo((int)PlaybackTimeline.mediaSeek(frozen,Chart.LEAD));
                }catch(Exception error){
                    mediaSeeking=false;
                    soundtrackFailed=true;videoFrameReady=false;
                }
            }
            invalidate();
        }
        long now(){
            if(mediaSeeking)return frozen;
            long uptime=SystemClock.uptimeMillis();
            long elapsed=uptime-start;
            // Freeze at the first note until a practice-bar audio seek
            // has completed; prevents decoder loading time causing MISS.
            if(practiceMode && !soundtrackStarted && !soundtrackFailed)
                return Math.min(elapsed,Chart.LEAD+practiceStartMs);
            if((song==3 || song==FlagshipSong.SONG_ID) && soundtrackStarted
                    && !soundtrackFailed && soundtrack!=null){
                if(soundtrackCompleted){
                    return PlaybackTimeline.completedTime(completionChartTime,
                        uptime-completionUptime);
                }
                try{return PlaybackTimeline.chartTime(elapsed,true,
                    soundtrack.getCurrentPosition(),Chart.LEAD);}
                catch(Exception ignored){soundtrackFailed=true;videoFrameReady=false;}
            }
            return PlaybackTimeline.chartTime(elapsed,false,0,Chart.LEAD);
        }
        long inputTime(MotionEvent event){
            if((song==3 || song==FlagshipSong.SONG_ID) &&
                    soundtrackStarted && !soundtrackFailed){
                long sampledAt=SystemClock.uptimeMillis();
                long timeline=now();
                float rate=practiceMode?PracticeTempo.rate(practiceTempoPercent):1f;
                return PlaybackTimeline.inputTime(timeline,
                    event.getEventTime(),sampledAt,rate);
            }
            return event.getEventTime()-start;
        }
        String songTitle(){return song==3?importedTitle:Chart.TITLES[song];}
        String flagshipBestKey(){
            return "best-original-moonlake-"+flagshipDifficulty+"-"+keyboardKeys;
        }
        String bestKey(){
            if(song==FlagshipSong.SONG_ID)
                return "best-original-moonlake-"+flagshipDifficulty+"-"+keyboardKeys;
            return song==3?"best-import-v2-"+importedHash+"-"+
                importedDifficulty+"-"+(keyboardKeys==24?"24-":"")+
                getEdits(importedDifficulty).encode().hashCode():"best"+song;
        }
        void beginImported() {
            practiceMode=false;practiceSeekReady=false;mediaSeeking=false;
            if(importedPitches==null || importedPitches.isEmpty())return;
            if(!prepareSoundtrack()){menu();return;}
            clear();resetPerformance();song=3;
            importedHitAt=-10000000L;lastImportedMixAt=-10000000L;
            lastImportedMixGain=-1f;
            updateImportedMix(true);
            chart=new Chart(getEdits(importedDifficulty));
            nextBeat=0;feedbackAt=-10000;feedback=0;
            feedbackScoredType=Chart.Note.TAP;
            soundtrackStarted=false;
            mode=1;start=SystemClock.uptimeMillis();invalidate();
        }
        void begin(int s) {
            practiceMode=false;practiceSeekReady=false;mediaSeeking=false;
            closeSoundtrack();
            clear();resetPerformance();
            if(s==FlagshipSong.SONG_ID) {
                if(!ensureFlagshipSong() || !prepareFlagshipSoundtrack()) {
                    menu();return;
                }
                chart=new Chart(flagshipSong,flagshipDifficulty,keyboardKeys);
                nextBeat=0;
            }else{
                chart=new Chart(s,keyboardKeys);
                nextBeat=-(int)(Chart.LEAD/chart.beat);
            }
            song=s;
            feedbackAt=-10000;feedback=0;
            feedbackScoredType=Chart.Note.TAP;
            soundtrackStarted=false;
            mode=1;start=SystemClock.uptimeMillis();invalidate();
        }

        /** Each rehearsal pass starts with a 1.2s count-in and native audio. */
        void beginFlagshipPractice(int firstBar,int endBar,boolean repeat){
            practiceRuns=0;practiceMisses=0;
            startFlagshipPracticePass(firstBar,endBar,repeat);
        }
        void startFlagshipPracticePass(int firstBar,int endBar,boolean repeat){
            PracticeRange range=new PracticeRange(firstBar,endBar,repeat);
            closeSoundtrack();clear();resetPerformance();silence();
            if(!ensureFlagshipSong() || !prepareFlagshipSoundtrack()){
                menu();return;
            }
            practiceMode=true;practiceLoop=repeat;mediaSeeking=false;
            practiceStartBar=firstBar;practiceEndBar=endBar;
            practiceStartMs=range.startMs();
            chart=new Chart(flagshipSong,flagshipDifficulty,keyboardKeys,
                firstBar,endBar);
            song=FlagshipSong.SONG_ID;nextBeat=0;
            feedback=0;feedbackAt=-10000;feedbackScoredType=Chart.Note.TAP;
            soundtrackStarted=false;
            practiceSeekReady=false;
            mode=1;
            start=SystemClock.uptimeMillis()-
                (Chart.LEAD+practiceStartMs-1200);
            try{
                soundtrack.setOnSeekCompleteListener(mp->{
                    if(practiceMode && mode==1 && !soundtrackStarted){
                        practiceSeekReady=true;invalidate();
                    }
                });
                soundtrack.seekTo((int)practiceStartMs);
            }catch(Exception error){
                soundtrackFailed=true;practiceSeekReady=true;
            }
            invalidate();
        }

        void finish() {
            chart.advance(Long.MAX_VALUE);
            closeSoundtrack();
            if(practiceMode){
                practiceRuns++;
                practiceMisses+=chart.missed;
                if(practiceLoop){
                    startFlagshipPracticePass(practiceStartBar,practiceEndBar,true);
                    return;
                }
                previousBestScore=0;previousScore=-1;newBest=false;
                currentFullCombo=PerformanceGoals.fullCombo(chart.perfect,
                    chart.great,chart.good,chart.missed,chart.notes.size());
                currentAllPerfect=PerformanceGoals.allPerfect(chart.perfect,
                    chart.great,chart.good,chart.missed,chart.notes.size());
                clear();mode=3;invalidate();
                return;
            }
            String key=bestKey();
            previousBestScore=prefs.getInt(key,0);
            previousScore=prefs.getInt("last-"+key,-1);
            newBest=chart.score()>previousBestScore;
            currentFullCombo=PerformanceGoals.fullCombo(chart.perfect,chart.great,
                chart.good,chart.missed,chart.notes.size());
            currentAllPerfect=PerformanceGoals.allPerfect(chart.perfect,chart.great,
                chart.good,chart.missed,chart.notes.size());
            everFullCombo=currentFullCombo||prefs.getBoolean("fc-"+key,false);
            everAllPerfect=currentAllPerfect||prefs.getBoolean("ap-"+key,false);
            SharedPreferences.Editor record=prefs.edit();
            if(newBest)record.putInt(key,chart.score());
            record.putInt("last-"+key,chart.score());
            if(currentFullCombo)record.putBoolean("fc-"+key,true);
            if(currentAllPerfect)record.putBoolean("ap-"+key,true);
            if(song==FlagshipSong.SONG_ID){
                int[] barMiss=PracticeRange.missesByBar(chart);
                worstBar=PracticeRange.worstBar(barMiss);
                worstBarMisses=barMiss[worstBar];
                record.putInt("worstbar-"+key,worstBar);
                record.putInt("worstcount-"+key,worstBarMisses);
            }else {worstBar=-1;worstBarMisses=0;}
            record.apply();
            clear();mode=3;invalidate();
        }
        void rr(Canvas c,float a,float b,float d,float e,float radius,int color) {
            p.setShader(null);p.setStyle(Paint.Style.FILL);
            p.setColor(color);tmp.set(a,b,d,e);c.drawRoundRect(tmp,radius,radius,p);
        }
        void label(Canvas c,String t,float x,float y,float size,int color,Paint.Align align,boolean title) {
            p.setColor(color);p.setTypeface(title?header:body);p.setTextSize(size);p.setTextAlign(align);c.drawText(t,x,y,p);
        }
        void left(Canvas c,String t,float x,float y,float size,int color){label(c,t,x,y,size,color,Paint.Align.LEFT,false);}
        void center(Canvas c,String t,float y,float size,int color){label(c,t,w/2,y,size,color,Paint.Align.CENTER,false);}
        void right(Canvas c,String t,float x,float y,float size,int color){label(c,t,x,y,size,color,Paint.Align.RIGHT,false);}
        void button(Canvas c,RectF b,float x,float y,float width,float height,
                    String title,boolean on){
            b.set(x,y,x+width,y+height);
            rr(c,b.left,b.top,b.right,b.bottom,9*dp,
                on?0xffb9dcd4:0xb51a2b42);
            p.setShader(null);p.setColor(on?0x996f9b91:0x8899aaac);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(.8f*dp);
            tmp.set(b.left+.8f*dp,b.top+.8f*dp,b.right-.8f*dp,b.bottom-.8f*dp);
            c.drawRoundRect(tmp,9*dp,9*dp,p);
            p.setStyle(Paint.Style.FILL);
            label(c,title,b.centerX(),b.centerY()+5*dp,14*dp,
                on?0xff173242:INK,Paint.Align.CENTER,false);
        }

        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            if(mode==1 || mode==2){
                frameTiming.sample(SystemClock.elapsedRealtimeNanos());
                int window=frameTiming.completedWindows();
                if(window!=observedFrameWindow){
                    observedFrameWindow=window;
                    renderQuality.observe(frameTiming.fps(),frameTiming.slowPercent());
                }
            }
            if(usingVideoFrame()){
                // An opaque previous UI frame otherwise remains cached over
                // the TextureView. Clear the overlay before drawing notes.
                c.drawColor(android.graphics.Color.TRANSPARENT,
                    android.graphics.PorterDuff.Mode.CLEAR);
            }else c.drawColor(BG);
            float available = getWidth()-getPaddingLeft()-getPaddingRight();
            h=getHeight()-getPaddingTop()-getPaddingBottom();
            // Landscape tablet: draw to the real viewport, not a 650dp portrait strip.
            // Match typography to the physical playfield height, not just
            // Android's user-adjustable density, which can make 11-inch
            // landscape labels tiny at 1600x1000 and above.
            dp=PlayfieldScale.dp(h);
            w=available;
            if(w<10 || h<10)return;
            x0=getPaddingLeft()+(available-w)/2; y0=getPaddingTop();
            if(mode!=lastDrawnMode){
                lastDrawnMode=mode;
                screenRevealAt=SystemClock.uptimeMillis();
                // Screen readers and emulator UI smoke checks can observe
                // mode changes even though Canvas draws the individual UI.
                final String[] screenNames={
                    "曲選択","演奏中","フリー演奏","リザルト",
                    "一時停止","演奏設定","タイミング調整"};
                setContentDescription("PianoPulse "+screenNames[
                    Math.max(0,Math.min(mode,screenNames.length-1))]);
            }
            c.save(); c.translate(x0,y0);
            if(mode==0) drawMenu(c);
            else if(mode==3) drawResults(c);
            else if(mode==5) drawSettings(c);
            else if(mode==6) drawCalibration(c);
            else {
                if(mode==1) {
                    long t=now();
                    if((song==3 || song==FlagshipSong.SONG_ID)
                            && soundtrack!=null && !soundtrackStarted
                            && !soundtrackFailed
                            && (!practiceMode || practiceSeekReady)
                            && t>=Chart.LEAD+
                                (practiceMode?practiceStartMs:0)){
                        try{
                            soundtrack.start();
                            soundtrackStarted=true;
                            applyPracticeTempoAfterStart(soundtrack);
                            t=now();
                        }catch(Exception error){
                            soundtrackFailed=true;videoFrameReady=false;
                        }
                    }
                    if(song==3)updateImportedMix(false);
                    int judgedBefore=chart.perfect+chart.great+chart.good;
                    int missedNow=chart.advance(t-scoredOffset());
                    if(missedNow>0){
                        feedback=4;feedbackAt=t;
                        feedbackScoredType=chart.latestScoredType;
                    }else if(chart.perfect+chart.great+chart.good>judgedBefore){
                        feedback=chart.latestVerdict;feedbackAt=t;
                        feedbackScoredType=chart.latestScoredType;
                    }
                    if(t>=chart.end+Math.max(0,scoredOffset())){
                        finish();c.restore();return;
                    }
                    long scheduled=Chart.LEAD+nextBeat*(long)chart.beat;
                    if(song!=3 && song!=FlagshipSong.SONG_ID
                            && t>=scheduled && scheduled<chart.end-300) {
                        int current=(int)Math.floor((double)(t-Chart.LEAD)/chart.beat);
                        int[] bass={0,5,7,0};
                        if(t-(Chart.LEAD+current*(long)chart.beat)<85) {
                            int key=current<0?0:bass[(current/4)%4];
                            play(key,current%4==0?.30f:.19f,current%2==0?.5f:.75f);
                        }
                        nextBeat=current+1;
                    }
                }
                drawGame(c, mode==1?now():mode==4?frozen:0);
                if((mode==1 || mode==2) && showFps && frameTiming.fps()>0){
                    PlayHudLayout g=PlayHudLayout.of(w,h,dp,margin,fieldTop);
                    // Diagnostics live in the gap between song title and score.
                    // The old x=.61w position could cover the live score panel.
                    String status="FPS "+frameTiming.fps()+" / 遅延 "+
                        frameTiming.slowPercent()+"%"+
                        (lowDetail()?" 軽量":"");
                    float diagnosticWidth=Math.max(35*dp,
                        g.statLeft-g.titleRight-17*dp);
                    p.setTypeface(Typeface.create("sans-serif-light",Typeface.NORMAL));
                    p.setTextSize(10*dp);
                    float fit=Math.min(10*dp,10*dp*diagnosticWidth/
                        Math.max(1f,p.measureText(status)));
                    right(c,status,g.statLeft-8*dp,topSafeLabel(dp),
                        Math.max(7*dp,fit),SUB);
                }
                if(mode==4) {
                    c.drawColor(0xd9111a29);
                    center(c,"一時停止",h*.42f,30*dp,INK);
                    float bw=Math.min(w*.40f,320*dp);
                    float top=h*.455f;
                    button(c,primary,(w-bw)/2,top,bw,49*dp,"つづける",true);
                    button(c,secondary,(w-bw)/2,top+57*dp,bw,47*dp,
                        "曲選択へ",false);
                    button(c,volumeButton,(w-bw)/2,top+114*dp,bw,45*dp,
                        "音量バランス",false);
                    if(song==FlagshipSong.SONG_ID)
                        button(c,practiceButton,(w-bw)/2,top+168*dp,bw,40*dp,
                            "小節から練習",false);
                }
                if(mode==1 || mode==2) postInvalidateOnAnimation();
            }
            long revealAge=SystemClock.uptimeMillis()-screenRevealAt;
            int veil=ScreenTransition.veilAlpha(revealAge,mode==1 || mode==2);
            if(veil>0){
                p.setShader(null);p.setStyle(Paint.Style.FILL);
                p.setColor(android.graphics.Color.argb(veil,7,16,28));
                c.drawRect(0,0,w,h,p);
                postInvalidateOnAnimation();
            }
            c.restore();
            // Idle parallax refresh is intentionally slower than gameplay.
            // Gameplay keeps its own vsync-paced animation and touch timing.
            if(mode==0 || mode==3 || mode==5 || mode==6)postInvalidateDelayed(50);
        }

        void drawMenu(Canvas c) {
            if(w>h*1.25f){drawMenuLandscape(c);return;}
            stage.backdrop(c,w,h,0,57);
            float x=18*dp, top=h*.10f, available=w-2*x;
            left(c,"M I S T   S O N A T A    /    P I A N O",x,top,11*dp,MINT);
            label(c,"PianoPulse",x,top+54*dp,Math.min(52*dp,w*.14f),INK,Paint.Align.LEFT,true);
            left(c,"光が鍵盤に届いたら、タップ。",x,top+83*dp,15*dp,SUB);
            float row=Math.min(58*dp,Math.max(27*dp,(h-top-289*dp)/4));
            float sy=top+108*dp;
            for(int i=0;i<4;i++){
                float y=sy+i*(row+8*dp);
                int id=i==3?FlagshipSong.SONG_ID:i;
                songButtons[i].set(x,y,x+available,y+row);
                rr(c,x,y,x+available,y+row,12*dp,PANEL);
                left(c,"0"+(i+1),x+13*dp,y+row*.52f,13*dp,MINT);
                left(c,Chart.TITLES[id],x+43*dp,y+row*.50f,17*dp,INK);
                left(c,Chart.LEVELS[id],x+43*dp,y+row*.77f,10*dp,SUB);
                int best=id==FlagshipSong.SONG_ID?
                    prefs.getInt("best-original-moonlake-"+flagshipDifficulty+"-"+keyboardKeys,0):
                    prefs.getInt("best"+i,0);
                right(c,best>0?String.format(java.util.Locale.US,"%,d",best):"▶",
                    x+available-14*dp,y+row*.61f,13*dp,GOLD);
            }
            float py=sy+4*(row+8*dp)+4*dp;
            button(c,importButton,x,py,available,43*dp,
                importedPitches!=null?"音声・動画 / 前回の曲":"音声・動画から譜面を自動生成",true);
            button(c,practice,x,py+49*dp,available,40*dp,"フリー演奏",false);
            float oy=py+96*dp;
            button(c,settingsButton,x,oy,available,39*dp,"演奏設定  /  速度・光・判定",false);
        }

        // Quiet, gallery-like composition: scenery remains the hero.
        private void refinedOutline(Canvas c,RectF b,float r,int color){
            p.setShader(null);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(.65f*dp,.8f));
            p.setColor(color);
            c.drawRoundRect(b,r,r,p);
            p.setStyle(Paint.Style.FILL);
        }
        private void hairline(Canvas c,float x1,float y,float x2,int color){
            p.setShader(null);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(.6f,.85f*dp));
            p.setColor(color);
            c.drawLine(x1,y,x2,y,p);
            p.setStyle(Paint.Style.FILL);
        }
        private void drawSongSelection(Canvas c,int index,float x,float y,
                float width,float height,float appear){
            RectF b=songButtons[index];
            b.set(x,y,x+width,y+height);
            boolean pressed=index==menuPressedSong;
            rr(c,x,y,x+width,y+height,8*dp,
                pressed?0xcc283f52:0xc11a293a);
            refinedOutline(c,b,8*dp,pressed?0xaaaacfc6:0x6187999f);
            // Delicate edge engraving; no flashy animated borders.
            rr(c,x+1.5f*dp,y+height*.18f,x+3*dp,y+height*.82f,
                dp,pressed?0xffe6d5aa:0x9db9c7c6);
            String number="0"+(index+1);
            int songId=index==3?FlagshipSong.SONG_ID:index;
            label(c,number,x+18*dp,y+height*.53f,14*dp,
                pressed?GOLD:0xffc9c0a9,Paint.Align.LEFT,true);
            hairline(c,x+49*dp,y+height*.22f,x+49*dp,0x508f9ba1);
            label(c,Chart.TITLES[songId],x+66*dp,y+height*.48f,
                Math.min(18*dp,height*.28f),INK,Paint.Align.LEFT,true);
            left(c,Chart.LEVELS[songId],x+66*dp,y+height*.76f,
                10.5f*dp,0xffb6c1c4);
            int best=songId==FlagshipSong.SONG_ID?
                prefs.getInt("best-original-moonlake-"+flagshipDifficulty+"-"+keyboardKeys,0):
                prefs.getInt("best"+index,0);
            if(best>0){
                right(c,String.format(java.util.Locale.US,"BEST  %,d",best),
                    x+width-27*dp,y+height*.72f,10.5f*dp,GOLD);
            }else{
                right(c,"NEW  /  未演奏",x+width-27*dp,y+height*.72f,
                    10*dp,SUB);
            }
            right(c,"›",x+width-10*dp,y+height*.50f,
                20*dp,pressed?GOLD:0xffb4c5cd);
        }
        void drawMenuLandscape(Canvas c){
            final long uptime=SystemClock.uptimeMillis();
            stage.backdrop(c,w,h,uptime,46);
            float left=w*.068f, right=w*.515f, panelW=w*.410f;
            float leading=h*.175f;
            left(c,"P I A N O P U L S E   /   M O O N L A K E",
                left,leading,11*dp,GOLD);
            hairline(c,left,leading+13*dp,left+w*.275f,0x67dfcda5);
            label(c,"PianoPulse",left,h*.34f,
                Math.min(62*dp,h*.092f),0xfff1f0ea,Paint.Align.LEFT,true);
            left(c,"音が、夜の景色を変えていく。",left,h*.421f,
                16*dp,0xffd8e0da);
            left(c,"11インチ横画面  /  ピアノリズムゲーム",
                left,h*.477f,11.5f*dp,0xffaabdc4);
            // A few subdued fine lines: handcrafted instrument motif.
            float motifY=h*.595f;
            for(int i=0;i<4;i++){
                float y=motifY+i*9*dp;
                p.setShader(null);p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(.8f*dp);
                p.setColor(i==1?0x76dac8ab:0x448aa5b2);
                tmp.set(left,y,left+w*.31f,y+18*dp);
                c.drawArc(tmp,188,145,false,p);
            }
            p.setStyle(Paint.Style.FILL);
            left(c,"01  CHOOSE A SONG",left,h*.748f,11*dp,GOLD);
            left(c,"好きな曲を取り込み、演奏と譜面編集も可能。",
                left,h*.794f,12*dp,SUB);
            left(c,"ORIGINAL  /  ATMOSPHERIC  /  PIANO",
                left,h*.903f,10*dp,0xffa2b0b5);
            float top=h*.124f, row=Math.min(58*dp,h*.094f);
            float gap=Math.min(9*dp,h*.012f);
            for(int i=0;i<4;i++)
                drawSongSelection(c,i,right,top+i*(row+gap),panelW,row,1f);
            float y=top+4*(row+gap)+6*dp;
            float actionH=Math.min(47*dp,h*.070f);
            float auxiliaryH=Math.min(43*dp,h*.062f);
            button(c,importButton,right,y,panelW,actionH,
                importedPitches==null?"音声・動画から譜面を作成":"音声・動画  /  前回の曲",true);
            button(c,practice,right,y+actionH+9*dp,panelW,auxiliaryH,
                "フリー演奏  /  タッチ確認",false);
            button(c,settingsButton,right,
                y+actionH+auxiliaryH+18*dp,panelW,auxiliaryH,
                "演奏設定  /  鍵盤・速度・画質",false);
        }
        void settingRowAt(Canvas c,float x,float y,float bw,String name,String value,
                          RectF minus,RectF plus){
            rr(c,x,y,x+bw,y+43*dp,8*dp,0xbb1b293d);
            button(c,minus,x+4*dp,y+4*dp,33*dp,34*dp,"−",false);
            button(c,plus,x+bw-37*dp,y+4*dp,33*dp,34*dp,"＋",false);
            label(c,name+"   "+value,x+bw*.5f,y+27*dp,
                13*dp,INK,Paint.Align.CENTER,false);
        }
        void drawCalibration(Canvas c){
            stage.backdrop(c,w,h,SystemClock.uptimeMillis(),60);
            long now=SystemClock.uptimeMillis();
            left(c,"P I A N O P U L S E   /   T I M I N G",
                w*.075f,h*.13f,11*dp,GOLD);
            left(c,"音とタッチのタイミング調整",w*.075f,h*.216f,28*dp,INK);
            left(c,"音を聴いて、拍のタイミングで画面中央をタップしてください。",
                w*.075f,h*.282f,13*dp,SUB);
            if(calibration==null)return;
            float cx=w*.50f,cy=h*.473f;
            long since=now-calibration.lastPulseAt();
            float pulse=Math.max(0,1f-Math.max(0,since)/380f);
            float radius=Math.min(h*.15f,75*dp);
            rr(c,cx-radius*1.7f,cy-radius*.65f,
                cx+radius*1.7f,cy+radius*.65f,12*dp,0xb01b3044);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2*dp);p.setColor(0xff91b9b8);
            c.drawCircle(cx,cy,radius*.53f,p);
            p.setColor(android.graphics.Color.argb(
                Math.round(130*pulse),224,211,180));
            c.drawCircle(cx,cy,radius*(.55f+.38f*(1-pulse)),p);
            p.setStyle(Paint.Style.FILL);
            label(c,calibration.finished()?"完了":"TAP",cx,cy+5*dp,
                17*dp,GOLD,Paint.Align.CENTER,true);
            int used=calibration.samples();
            left(c,"練習3拍 + 測定11拍  /  収集 "+used+"/"+
                calibration.expectedMeasurements(),w*.29f,h*.66f,
                12*dp,INK);
            if(used>0){
                int delay=calibration.medianMs();
                String sign=delay>0?"+":"";
                right(c,"中央値 "+sign+delay+"ms   /   ばらつき "+
                    calibration.medianAbsoluteDeviationMs()+"ms",
                    w*.84f,h*.66f,12*dp,MINT);
            }
            float y=h*.74f,buttonH=Math.min(h*.086f,43*dp);
            button(c,calibrationAgain,w*.16f,y,w*.21f,buttonH,
                "もう一度測る",false);
            button(c,calibrationApply,w*.395f,y,w*.23f,buttonH,
                calibration.sufficient()?
                    "推定値 "+calibration.suggestedOffset()+"ms を適用":
                    "測定後に適用",calibration.sufficient());
            button(c,calibrationExit,w*.65f,y,w*.19f,buttonH,
                "設定に戻る",false);
            String message=calibration.finished()?
                calibration.sufficient()?
                    "結果は音声遅延とタップの癖を含む推定値です。":
                    "タップが少ないか、ばらつきが大きい状態です。再測定してください。":
                "画面の光ではなく、聴こえたピアノ音に合わせてタップ。";
            center(c,message,h*.905f,11*dp,SUB);
        }

        void drawSettingsLandscape(Canvas c){
            stage.backdrop(c,w,h,SystemClock.uptimeMillis(),60);
            left(c,"P I A N O P U L S E   /   S E T T I N G S",
                w*.075f,h*.13f,12*dp,GOLD);
            left(c,"演奏設定",w*.075f,h*.22f,29*dp,INK);
            button(c,autoQualityToggle,w*.52f,h*.13f,w*.19f,35*dp,
                "描画自動調整  "+(autoQuality?"ON":"OFF"),false);
            button(c,fpsToggle,w*.72f,h*.13f,w*.20f,35*dp,
                "FPS表示  "+(showFps?"ON":"OFF"),false);
            float lx=w*.075f,rx=w*.525f,bw=w*.40f;
            // Compact five-row landscape grid keeps every control above
            // the bottom navigation even on shorter 16:10 tablets.
            float sy=h*.265f,gap=Math.min(59*dp,h*.105f);
            settingRowAt(c,lx,sy,bw,"ノーツ速度",visualSpeed+"%",
                speedMinus,speedPlus);
            settingRowAt(c,lx,sy+gap,bw,"ノーツサイズ",noteSize+"%",
                noteMinus,notePlus);
            String[] names={"なし","弱","標準","強"};
            settingRowAt(c,lx,sy+gap*2,bw,"打鍵エフェクト",names[effects],
                effectMinus,effectPlus);
            settingRowAt(c,lx,sy+gap*3,bw,"背景の暗さ",backgroundDim+"%",
                dimMinus,dimPlus);
            settingRowAt(c,lx,sy+gap*4,bw,"判定補正",
                (offset>0?"+":"")+offset+"ms",offsetMinus,offsetPlus);
            settingRowAt(c,rx,sy,bw,"動画背景",videoEnabled?"ON":"OFF",
                videoMinus,videoPlus);
            settingRowAt(c,rx,sy+gap,bw,"ピアノ鍵盤",keyboardKeys+"鍵",
                keysMinus,keysPlus);
            settingRowAt(c,rx,sy+gap*2,bw,"鍵盤の高さ",pianoHeight+"%",
                pianoHeightMinus,pianoHeightPlus);
            settingRowAt(c,rx,sy+gap*3,bw,"24鍵の表示",
                stackedKeyboard?"上下2段":"横一列",layoutMinus,layoutPlus);
            float by=sy+gap*4;
            button(c,customBackgroundButton,rx,by,bw*.34f,40*dp,
                "背景画像",false);
            button(c,layerPackButton,rx+bw*.35f,by,bw*.36f,40*dp,
                "レイヤーZIP",true);
            button(c,resetBackgroundButton,rx+bw*.72f,by,bw*.28f,40*dp,
                "初期背景",false);
            float backupY=by+47*dp;
            button(c,backupSaveButton,lx,backupY,bw*.49f,37*dp,
                "バックアップ保存",true);
            button(c,backupRestoreButton,lx+bw*.51f,backupY,bw*.49f,37*dp,
                "バックアップ復元",false);
            button(c,calibrationButton,rx,backupY,bw,37*dp,
                "音とタッチのタイミング調整",false);
            button(c,settingsBack,w*.37f,h-66*dp,w*.26f,42*dp,
                "曲選択へ戻る",true);
        }
        void drawResultsLandscape(Canvas c){
            long uptime=SystemClock.uptimeMillis();
            stage.backdrop(c,w,h,uptime,56);
            long elapsed=uptime-screenRevealAt;
            float reveal=1f-ScreenTransition.rise(elapsed);
            left(c,"P I A N O P U L S E   /   P E R F O R M A N C E",
                w*.075f,h*.14f,11*dp,GOLD);
            hairline(c,w*.075f,h*.17f,w*.925f,0x5ebac9bd);
            int perfect=chart.perfect,great=chart.great,good=chart.good,
                missed=chart.missed;
            int count=ResultPresentation.total(perfect,great,good,missed);
            int perfectRate=ResultPresentation.perfectPercent(
                perfect,great,good,missed);
            // A single quiet progress arc is a factual PERFECT proportion,
            // never a fictitious accuracy or fabricated completion metric.
            float cx=w*.284f,cy=h*.441f,radius=Math.min(h*.180f,w*.14f);
            tmp.set(cx-radius,cy-radius,cx+radius,cy+radius);
            p.setShader(null);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeWidth(Math.max(2.5f*dp,h*.008f));
            p.setColor(0x55788a97);
            c.drawArc(tmp,-90,360,false,p);
            p.setColor(0xffc9dfd0);
            c.drawArc(tmp,-90,360f*perfectRate/100f*reveal,false,p);
            p.setStyle(Paint.Style.FILL);
            p.setStrokeCap(Paint.Cap.BUTT);
            label(c,chart.rank(),cx,cy+Math.min(47*dp,h*.067f),
                Math.min(98*dp,h*.160f),0xfff3e5c8,
                Paint.Align.CENTER,true);
            label(c,"RANK",cx,cy-radius-18*dp,11*dp,GOLD,
                Paint.Align.CENTER,false);
            label(c,String.format(java.util.Locale.US,"%,d",chart.score()),
                cx,h*.731f,Math.min(35*dp,h*.060f),INK,
                Paint.Align.CENTER,true);
            label(c,practiceMode?"PRACTICE  /  NO RECORD":
                    newBest?"NEW BEST":"SCORE  /  100,000",
                cx,h*.787f,12*dp,newBest?GOLD:SUB,
                Paint.Align.CENTER,false);
            label(c,"PERFECT率  "+perfectRate+"%",
                cx,h*.861f,13*dp,0xffbfdacf,
                Paint.Align.CENTER,false);

            float x=w*.535f,bw=w*.37f;
            label(c,"J U D G E M E N T",x,h*.244f,13*dp,
                GOLD,Paint.Align.LEFT,false);
            right(c,count+" NOTES",x+bw,h*.244f,11*dp,SUB);
            String[] labels={"PERFECT","GREAT","GOOD","MISS"};
            int[] totals={perfect,great,good,missed};
            int[] colors={0xffc6ddc9,0xffb1cbdc,0xffe7cb98,0xffa38f96};
            float[] fractions=ResultPresentation.fractions(
                perfect,great,good,missed);
            float top=h*.305f,spacing=Math.min(74*dp,h*.105f);
            for(int i=0;i<4;i++){
                float y=top+i*spacing;
                label(c,labels[i],x,y,12*dp,colors[i],
                    Paint.Align.LEFT,false);
                right(c,""+totals[i],x+bw,y,16*dp,INK);
                rr(c,x,y+9*dp,x+bw,y+13*dp,1.5f*dp,0x6871828b);
                float fill=bw*fractions[i]*reveal;
                if(fill>0)
                    rr(c,x,y+9*dp,x+fill,y+13*dp,1.5f*dp,colors[i]);
            }
            String goal=PerformanceGoals.completedLabel(
                currentFullCombo,currentAllPerfect);
            left(c,goal,x,h*.682f,12*dp,currentFullCombo?GOLD:SUB);
            left(c,practiceMode?"区間練習：通常記録には反映しません":
                    PerformanceGoals.previousAttemptDelta(previousScore,
                        chart.score()),x,h*.725f,11*dp,
                newBest?MINT:SUB);
            if(!practiceMode && song==FlagshipSong.SONG_ID && worstBarMisses>0){
                left(c,"苦手：第"+(worstBar+1)+"小節  /  MISS "+worstBarMisses+"回",
                    x,h*.758f,11*dp,GOLD);
            }
            float buttonY=h*.791f,buttonH=Math.min(41*dp,h*.066f);
            button(c,primary,x,buttonY,bw,buttonH,
                practiceMode?"もう一度練習":"もう一度演奏",true);
            button(c,secondary,x,buttonY+buttonH+8*dp,bw,buttonH,
                "曲選択へ戻る",false);
            if(song==FlagshipSong.SONG_ID){
                button(c,practiceResultButton,x+bw*.57f,h*.188f,bw*.43f,
                    Math.min(29*dp,h*.042f),"小節練習",false);
            }
        }

        void settingRow(Canvas c,float y,String name,String value,RectF minus,RectF plus) {
            float x=18*dp;
            rr(c,x,y,w-x,y+43*dp,9*dp,PANEL);
            button(c,minus,x+5*dp,y+4*dp,34*dp,34*dp,"−",false);
            button(c,plus,w-x-39*dp,y+4*dp,34*dp,34*dp,"＋",false);
            center(c,name+"   "+value,y+27*dp,13*dp,INK);
        }
        void drawSettings(Canvas c) {
            if(w>h*1.25f){drawSettingsLandscape(c);return;}
            stage.backdrop(c,w,h,0,58);
            left(c,"P I A N O P U L S E  /  S E T T I N G S",18*dp,h*.11f,11*dp,MINT);
            left(c,"演奏設定",18*dp,h*.18f,Math.min(30*dp,w*.085f),INK);
            float top=h*.235f;
            float gap=Math.min(64*dp,Math.max(40*dp,(h-top-138*dp)/6f));
            settingRow(c,top,"ノーツ速度",visualSpeed+"%",speedMinus,speedPlus);
            String[] names={"なし","弱","標準","強"};
            settingRow(c,top+gap,"打鍵エフェクト",names[effects],effectMinus,effectPlus);
            settingRow(c,top+gap*2,"背景の暗さ",backgroundDim+"%",dimMinus,dimPlus);
            settingRow(c,top+gap*3,"判定補正",(offset>0?"+":"")+offset+" ms",offsetMinus,offsetPlus);
            settingRow(c,top+gap*4,"動画背景",videoEnabled?"ON":"OFF",videoMinus,videoPlus);
            settingRow(c,top+gap*5,"ピアノ鍵盤",keyboardKeys+"鍵",keysMinus,keysPlus);
            settingRow(c,top+gap*6,"24鍵の表示",
                stackedKeyboard?"2段・拡大":"横一列",layoutMinus,layoutPlus);
            if(h>690*dp)
                center(c,"ノーツ速度は見た目のみ変更・採点時刻はそのまま",
                    h*.84f,11*dp,SUB);
            button(c,settingsBack,18*dp,h-57*dp,w-36*dp,44*dp,"曲選択へ戻る",true);
        }
        private float topSafeLabel(float scale){
            return 27*scale;
        }
        void drawGame(Canvas c,long t) {
            margin=11*dp;
            fieldTop=Math.min(90*dp,h*.21f);
            int keyCount=mode==2?keyboardKeys:chart==null?12:chart.keyCount;
            boolean twoRows=KeyboardViewport.stacked(keyCount,stackedKeyboard);
            line=TabletLayout.judgmentLine(h,twoRows,pianoHeight);
            keysBottom=h-11*dp;
            int sceneDim=song==FlagshipSong.SONG_ID && mode!=2?
                FlagshipSong.sceneDim(t,backgroundDim):backgroundDim;
            stage.draw(c,w,h,margin,fieldTop,line,keysBottom,dp,t,chart,active,flash,
                visualSpeed,effects,sceneDim,mode==2,usingVideoFrame(),
                keyCount,twoRows,lowDetail(),noteSize,
                mode==1 && song==3 && importedPerformanceMode);
            String level=mode==2?"PIANO PRACTICE":
                song==3?ImportedChartBuilder.NAMES[importedDifficulty]:
                song==FlagshipSong.SONG_ID?
                    (practiceMode?"小節練習 "+(practiceStartBar+1)+"〜"+
                        practiceEndBar+(practiceLoop?"  LOOP":"")+"  /  "+
                        practiceTempoPercent+"%  /  ":
                        ImportedChartBuilder.NAMES[flagshipDifficulty]+"  /  ")+
                        (practiceMode?PracticeTempo.effectiveBpm(
                            FlagshipSong.BPM,practiceTempoPercent):
                            FlagshipSong.BPM)+" BPM":
                    Chart.LEVELS[song];
            hud.draw(c,w,h,dp,margin,fieldTop,t,chart,
                mode==2?"Free Play":songTitle(),level,pauseButton,mode==2,keyCount);
            if(mode==2)
                left(c,"指の位置と鳴る音階を確認できます",
                    margin+5*dp,fieldTop+22*dp,11*dp,SUB);
            c.save(); c.clipRect(margin,fieldTop,w-margin,line);
            if(mode!=2 && t<Chart.LEAD-350)
                center(c,t<500?"READY":"鍵盤をタップ",
                    fieldTop+(line-fieldTop)*.46f,22*dp,INK);
            int feedbackDuration=PerformanceFeedback.durationMs(
                feedback,feedbackScoredType);
            if(mode!=2 && feedback>0 && t-feedbackAt<feedbackDuration){
                float phase=VisualMotion.clamp(
                    (t-feedbackAt)/(float)feedbackDuration);
                float lift=VisualMotion.easeOut(phase)*11*dp;
                int base=feedback==4?0xffff979d:
                    feedback==1?0xffe8dbc2:
                    feedback==2?GOLD:feedback==5?MINT:INK;
                int faded=android.graphics.Color.argb(
                    (int)(255*VisualMotion.fade(phase)),
                    android.graphics.Color.red(base),
                    android.graphics.Color.green(base),
                    android.graphics.Color.blue(base));
                float y=fieldTop+(line-fieldTop)*.53f-lift;
                center(c,PerformanceFeedback.label(feedback,feedbackScoredType),
                    y,feedbackScoredType==Chart.Note.TAP?22*dp:20*dp,faded);
                // A single quiet accent conveys a sustained HOLD or a
                // traversed SLIDE; TAP remains brief and narrow.
                // This is visual-only and never indicates an unearned hit.
                if(feedback<=3){
                    float width=PerformanceFeedback.underlineWidth(
                        feedback,feedbackScoredType,phase)*w;
                    int alpha=PerformanceFeedback.accentAlpha(
                        feedback,feedbackScoredType,phase);
                    if(feedback==1 && chart!=null && chart.perfectStreak>=5)
                        alpha=Math.min(130,alpha+Math.round(20*(1f-phase)));
                    p.setColor(android.graphics.Color.argb(alpha,218,207,173));
                    p.setStrokeWidth(Math.max(dp,1f));
                    c.drawLine(w*.5f-width*.5f,y+11*dp,
                        w*.5f+width*.5f,y+11*dp,p);
                }
            }
            if(mode==2){
                int pressed=-1,pressedCount=0;
                for(int key=0;key<keyboardKeys;key++){
                    if(active[key]>0){
                        if(pressed<0)pressed=key;
                        pressedCount++;
                    }
                }
                String guide=pressed>=0?
                    PianoKeys.label(pressed)+(pressedCount>1?
                        "  +"+(pressedCount-1)+" keys":""):
                    keyboardKeys==24?"C4  —  B5":"C4  —  B4";
                center(c,guide,fieldTop+(line-fieldTop)*.51f,23*dp,
                    pressed>=0?GOLD:MINT);
            }
            c.restore();
        }

        boolean isBlack(int key){ for(int k:Chart.BLACK)if(k==key)return true;return false; }
        float keyCenter(int key,float kw){
            for(int i=0;i<7;i++) if(Chart.WHITE[i]==key) return margin+(i+.5f)*kw;
            for(int i=0;i<5;i++) if(Chart.BLACK[i]==key)return margin+Chart.BLACK_BOUNDARIES[i]*kw;
            return margin;
        }

        void drawResults(Canvas c) {
            if(w>h*1.25f){drawResultsLandscape(c);return;}
            stage.backdrop(c,w,h,0,58);
            float x=19*dp, top=h*.13f;
            center(c,"R E S U L T   /   "+songTitle(),top,13*dp,MINT);
            label(c,chart.rank(),w/2,top+81*dp,73*dp,GOLD,Paint.Align.CENTER,true);
            center(c,String.format(java.util.Locale.US,"%,d",chart.score())+(newBest?"  NEW BEST":""),top+118*dp,24*dp,INK);
            float y=top+140*dp;
            rr(c,x,y,w-x,y+73*dp,13*dp,PANEL);
            String[] names={"PERFECT","GREAT","GOOD","MISS"};
            int[] totals={chart.perfect,chart.great,chart.good,chart.missed};
            for(int i=0;i<4;i++){
                float xx=x+(w-x*2)*(i+.5f)/4;
                label(c,names[i],xx,y+26*dp,10*dp,SUB,Paint.Align.CENTER,false);
                label(c,""+totals[i],xx,y+52*dp,19*dp,INK,Paint.Align.CENTER,false);
            }
            center(c,"最大コンボ  "+chart.bestCombo,y+90*dp,13*dp,MINT);
            center(c,practiceMode?"区間練習 / 通常記録は更新しません":
                PerformanceGoals.completedLabel(currentFullCombo,currentAllPerfect),
                y+112*dp,12*dp,currentFullCombo?GOLD:SUB);
            center(c,practiceMode?"":PerformanceGoals.previousAttemptDelta(
                previousScore,chart.score()),y+133*dp,11*dp,SUB);
            button(c,primary,x,y+147*dp,w-2*x,43*dp,
                practiceMode?"もう一度練習":"もう一度",true);
            button(c,secondary,x,y+196*dp,w-2*x,43*dp,"曲選択へ",false);
            if(song==FlagshipSong.SONG_ID)
                button(c,practiceResultButton,x,y+245*dp,w-2*x,40*dp,
                    "苦手な小節を練習",false);
        }

        private int keyFor(MotionEvent event,int index){
            float x=event.getX(index)-x0,y=event.getY(index)-y0;
            int keys=mode==2?keyboardKeys:chart==null?12:chart.keyCount;
            return KeyboardViewport.keyAt(x-margin,w-2*margin,
                (y-line)/(keysBottom-line),keys,stackedKeyboard);
        }
        /** New pointer starts its own note; chord fingers never share ownership. */
        void playTouch(MotionEvent event,int i) {
            if(mediaSeeking || (practiceMode && !practiceSeekReady))return;
            float x=event.getX(i)-x0,y=event.getY(i)-y0;
            if(event.getActionMasked()==MotionEvent.ACTION_DOWN && pauseButton.contains(x,y)){
                back();requireNewTap=true;return;
            }
            int k=keyFor(event,i);
            if(k<0)return;
            int id=event.getPointerId(i);
            // Prevent a second down event from double-counting a single pointer.
            if(held.indexOfKey(id)>=0)return;
            held.put(id,k);active[k]++;
            // Evaluate the actual touched key before selecting its volume.
            int hit=0;
            if(mode==1)hit=chart.press(id,k,inputTime(event)-scoredOffset());
            boolean performance=mode==1 && song==3 && importedPerformanceMode;
            float gain=ImportedPerformanceMix.pianoVelocity(
                hit,performance,mode==1&&rhythmSoundMode);
            play(k,gain,1f);
            if(performance && hit>0){
                importedHitAt=SystemClock.uptimeMillis();
                updateImportedMix(true);
            }
            flash[k]=event.getEventTime()+VisualMotion.HIT_MS;
            if(mode==1 && hit>0){
                feedback=hit;feedbackAt=now();
                feedbackScoredType=hit==5?Chart.Note.TAP:chart.latestScoredType;
            }
            invalidate();
        }
        void moveTouches(MotionEvent event) {
            if(mediaSeeking || (practiceMode && !practiceSeekReady))return;
            long t=inputTime(event);
            for(int j=0;j<event.getPointerCount();j++){
                int id=event.getPointerId(j);
                int old=held.get(id,-1);
                if(held.indexOfKey(id)<0)continue;
                int next=keyFor(event,j);
                // When the finger temporarily crosses a gap, do not MISS;
                // the actual end state is checked by the gesture engine.
                if(old==next)continue;
                if(old>=0)active[old]=Math.max(0,active[old]-1);
                held.put(id,next);
                if(next>=0)active[next]++;
                boolean arrived=false;
                if(mode==1)arrived=chart.moveWithArrival(id,next,t-scoredOffset());
                // No unrelated piano notes while a player traces the SLIDE.
                // A verified slide destination sounds once; freeplay remains
                // continuous as the finger moves.
                if(next>=0 && (mode==2||arrived)){
                    play(next,arrived?.79f:.52f,1f);
                    if(arrived && song==3 && importedPerformanceMode){
                        importedHitAt=SystemClock.uptimeMillis();
                        updateImportedMix(true);
                    }
                    flash[next]=event.getEventTime()+VisualMotion.HIT_MS;
                }
            }
            invalidate();
        }
        void releaseTouch(MotionEvent event,int i) {
            int id=event.getPointerId(i),position=held.indexOfKey(id);
            if(position<0)return;
            int old=held.get(id,-1);
            if(mode==1){
                int verdict=chart.release(id,inputTime(event)-scoredOffset());
                if(verdict>0){
                    feedback=verdict;feedbackAt=now();
                    feedbackScoredType=chart.latestScoredType;
                }
            }
            if(old>=0)active[old]=Math.max(0,active[old]-1);
            held.delete(id);
            invalidate();
        }
        @Override public boolean onTouchEvent(MotionEvent event) {
            int action=event.getActionMasked(),i=event.getActionIndex();
            if(action==MotionEvent.ACTION_CANCEL){
                menuPressedSong=-1;
                if(mode==1 && chart!=null)chart.cancelAll();
                clear();invalidate();return true;
            }
            if(mode==6){
                if(action==MotionEvent.ACTION_DOWN){
                    float tx=event.getX(0)-x0,ty=event.getY(0)-y0;
                    boolean control=calibrationAgain.contains(tx,ty) ||
                        calibrationApply.contains(tx,ty) ||
                        calibrationExit.contains(tx,ty);
                    if(!control && calibration!=null){
                        calibration.tap(event.getEventTime());
                        invalidate();
                    }
                }else if(action==MotionEvent.ACTION_UP){
                    float tx=event.getX(0)-x0,ty=event.getY(0)-y0;
                    if(calibrationExit.contains(tx,ty)){
                        leaveCalibration();
                    }else if(calibrationAgain.contains(tx,ty)){
                        startCalibration();
                    }else if(calibrationApply.contains(tx,ty) &&
                             calibration!=null && calibration.sufficient()){
                        offset=calibration.suggestedOffset();
                        prefs.edit().putInt("offset",offset).apply();
                        Toast.makeText(MainActivity.this,
                            "判定補正を "+offset+"ms に設定しました",
                            Toast.LENGTH_LONG).show();
                        leaveCalibration();
                    }
                }
                return true;
            }
            if(mode==1 || mode==2){
                if(action==MotionEvent.ACTION_DOWN || action==MotionEvent.ACTION_POINTER_DOWN)
                    playTouch(event,i);
                else if(action==MotionEvent.ACTION_MOVE)moveTouches(event);
                else if(action==MotionEvent.ACTION_UP || action==MotionEvent.ACTION_POINTER_UP)
                    releaseTouch(event,i);
                return true;
            }
            if(action==MotionEvent.ACTION_DOWN){
                requireNewTap=false;
                if(mode==0){
                    float tx=event.getX(0)-x0,ty=event.getY(0)-y0;
                    menuPressedSong=-1;
                    for(int j=0;j<songButtons.length;j++)
                        if(songButtons[j].contains(tx,ty))menuPressedSong=j;
                    invalidate();
                }
                return true;
            }
            if(action==MotionEvent.ACTION_MOVE && mode==0){
                float tx=event.getX(0)-x0,ty=event.getY(0)-y0;
                int next=-1;
                for(int j=0;j<songButtons.length;j++)
                    if(songButtons[j].contains(tx,ty))next=j;
                if(next!=menuPressedSong){menuPressedSong=next;invalidate();}
                return true;
            }
            if(action!=MotionEvent.ACTION_UP || requireNewTap)return true;
            float x=event.getX(i)-x0,y=event.getY(i)-y0;
            if(mode==0){
                int pressed=menuPressedSong;
                menuPressedSong=-1;
                for(int j=0;j<songButtons.length;j++)
                    if(pressed==j && songButtons[j].contains(x,y)){
                        if(j==3)MainActivity.this.chooseFlagshipDifficulty();
                        else begin(j);
                        return true;
                    }
                if(importButton.contains(x,y)){MainActivity.this.importOrReplay();return true;}
                if(practice.contains(x,y)){
                    clear();resetPerformance();mode=2;invalidate();
                }
                else if(settingsButton.contains(x,y)){mode=5;invalidate();}
            } else if(mode==5){
                if(calibrationButton.contains(x,y)){
                    startCalibration();
                    return true;
                }
                if(backupSaveButton.contains(x,y)){
                    MainActivity.this.exportBackup();
                    return true;
                } else if(backupRestoreButton.contains(x,y)){
                    MainActivity.this.pickRestoreBackup();
                    return true;
                }
                if(autoQualityToggle.contains(x,y)){
                    autoQuality=!autoQuality;
                    prefs.edit().putBoolean("autoQuality",autoQuality).apply();
                    resetPerformance();
                    invalidate();
                    return true;
                }
                if(fpsToggle.contains(x,y)){
                    showFps=!showFps;
                    prefs.edit().putBoolean("showFps",showFps).apply();
                    frameTiming.reset();
                    invalidate();
                    return true;
                }else if(customBackgroundButton.contains(x,y)){
                    MainActivity.this.pickBackground();
                    return true;
                } else if(layerPackButton.contains(x,y)){
                    MainActivity.this.pickLayerPack();
                    return true;
                } else if(resetBackgroundButton.contains(x,y)){
                    MainActivity.this.resetBackground();
                    return true;
                } else if(settingsBack.contains(x,y))menu();
                else if(speedMinus.contains(x,y)||speedPlus.contains(x,y)){
                    visualSpeed=StageSettings.speed(visualSpeed+(speedPlus.contains(x,y)?10:-10));
                    prefs.edit().putInt("visualSpeed",visualSpeed).apply();invalidate();
                } else if(noteMinus.contains(x,y)||notePlus.contains(x,y)){
                    noteSize=StageSettings.noteSize(noteSize+
                        (notePlus.contains(x,y)?10:-10));
                    prefs.edit().putInt("noteSize",noteSize).apply();
                    invalidate();
                } else if(effectMinus.contains(x,y)||effectPlus.contains(x,y)){
                    effects=StageSettings.effect(effects+(effectPlus.contains(x,y)?1:-1));
                    prefs.edit().putInt("effects",effects).apply();invalidate();
                } else if(dimMinus.contains(x,y)||dimPlus.contains(x,y)){
                    backgroundDim=StageSettings.dim(backgroundDim+
                        (dimPlus.contains(x,y)?5:-5));
                    prefs.edit().putInt("backgroundDim",backgroundDim).apply();invalidate();
                } else if(offsetMinus.contains(x,y)||offsetPlus.contains(x,y)){
                    offset=StageSettings.offset(offset+(offsetPlus.contains(x,y)?10:-10));
                    prefs.edit().putInt("offset",offset).apply();invalidate();
                } else if(videoMinus.contains(x,y)||videoPlus.contains(x,y)){
                    videoEnabled=!videoEnabled;
                    prefs.edit().putBoolean("videoBackground",videoEnabled).apply();
                    invalidate();
                } else if(keysMinus.contains(x,y)||keysPlus.contains(x,y)){
                    keyboardKeys=keyboardKeys==12?24:12;
                    importedEdits=new EditableChart[ImportedChartBuilder.NAMES.length];
                    prefs.edit().putInt("keyboardKeys",keyboardKeys).apply();
                    Toast.makeText(MainActivity.this,
                        keyboardKeys==24?"2オクターブ（C4～B5）":"1オクターブ（C4～B4）",
                        Toast.LENGTH_SHORT).show();
                    invalidate();
                } else if(pianoHeightMinus.contains(x,y)||pianoHeightPlus.contains(x,y)){
                    pianoHeight=StageSettings.keyboardHeight(pianoHeight+
                        (pianoHeightPlus.contains(x,y)?10:-10));
                    prefs.edit().putInt("pianoHeight",pianoHeight).apply();
                    invalidate();
                } else if(layoutMinus.contains(x,y)||layoutPlus.contains(x,y)){
                    stackedKeyboard=!stackedKeyboard;
                    prefs.edit().putBoolean("stackedKeyboard",stackedKeyboard).apply();
                    Toast.makeText(MainActivity.this,
                        stackedKeyboard?"24鍵：上下2段で押しやすく表示":"24鍵：横一列に表示",
                        Toast.LENGTH_SHORT).show();
                    invalidate();
                }
            } else if(mode==3 || mode==4){
                if(mode==4 && volumeButton.contains(x,y)){
                    MainActivity.this.showAudioBalanceDialog();
                    return true;
                }
                if(mode==4 && song==FlagshipSong.SONG_ID &&
                        practiceButton.contains(x,y)){
                    MainActivity.this.chooseFlagshipPracticePicker();
                    return true;
                }
                if(mode==3 && song==FlagshipSong.SONG_ID &&
                        practiceResultButton.contains(x,y)){
                    MainActivity.this.chooseFlagshipPracticePicker();
                    return true;
                }
                if(primary.contains(x,y)){
                    if(mode==3){
                        if(practiceMode)
                            startFlagshipPracticePass(practiceStartBar,
                                practiceEndBar,false);
                        else if(song==3)beginImported();
                        else begin(song);
                    }else resume();
                }else if(secondary.contains(x,y))menu();
            }
            performClick();
            return true;
        }
        @Override public boolean performClick(){super.performClick();return true;}
    }
}
