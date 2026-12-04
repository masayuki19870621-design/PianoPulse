package jp.pianopulse;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import java.io.File;
import java.io.IOException;

/** Inspect actual tracks and installed decoders instead of trusting extensions. */
final class MediaTrackProbe {
    static final class Result {
        final String audioMime,videoMime;
        final long durationUs;
        Result(String a,String v,long d){audioMime=a;videoMime=v;durationUs=d;}
        boolean hasVideo(){return videoMime!=null;}
    }
    private MediaTrackProbe(){}
    static Result inspect(File file) throws IOException {
        MediaExtractor extractor=new MediaExtractor();
        try {
            try{extractor.setDataSource(file.getAbsolutePath());}
            catch(Exception e){throw new IOException(
                "コンテナを読み取れません。音声入りMP4（AAC）などをお試しください。",e);}
            String audio=null,video=null;
            long duration=0;
            for(int i=0;i<extractor.getTrackCount();i++){
                MediaFormat f=extractor.getTrackFormat(i);
                String mime=f.getString(MediaFormat.KEY_MIME);
                if(MediaImportPolicy.isAudio(mime)&&audio==null)audio=mime;
                if(MediaImportPolicy.isVideo(mime)&&video==null)video=mime;
                if(f.containsKey(MediaFormat.KEY_DURATION))
                    duration=Math.max(duration,f.getLong(MediaFormat.KEY_DURATION));
            }
            if(audio==null)throw new IOException(
                "音声トラックがありません。音声入り動画を選んでください。");
            String limit=MediaImportPolicy.checkDuration(duration);
            if(limit!=null)throw new IOException(limit);
            MediaCodec decoder=null;
            try{decoder=MediaCodec.createDecoderByType(audio);}
            catch(Exception e){throw new IOException(MediaImportPolicy.decoderError(audio),e);}
            finally{if(decoder!=null)decoder.release();}
            return new Result(audio,video,duration);
        } finally {extractor.release();}
    }
}
