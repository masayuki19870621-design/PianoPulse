package jp.pianopulse;

/** Platform-independent policy for import limits, diagnostics and codec labels. */
final class MediaImportPolicy {
    static final long MAX_BYTES=512L*1024*1024;
    static final long MAX_DURATION_US=12L*60*1000000;
    static final long MAX_DECODE_NS=150L*1000000000;
    private MediaImportPolicy(){}
    static boolean isAudio(String mime){return mime!=null&&mime.startsWith("audio/");}
    static boolean isVideo(String mime){return mime!=null&&mime.startsWith("video/");}
    static String checkSize(long bytes){
        return bytes>MAX_BYTES?"ファイルが大きすぎます。512MB以下の動画・音声を選んでください。":null;
    }
    static String checkDuration(long microseconds){
        return microseconds>MAX_DURATION_US?
            "曲が長すぎます。現在の解析上限は12分です。短い動画を選んでください。":null;
    }
    static String decoderError(String mime){
        return "この音声形式は端末でデコードできません（"+
            (mime==null?"形式不明":mime)+"）。AAC音声入りMP4またはMP3をお試しください。";
    }
    static String explain(Throwable error){
        if(error instanceof java.util.concurrent.CancellationException)
            return "取り込みをキャンセルしました。以前の曲はそのまま利用できます。";
        if(error instanceof OutOfMemoryError)
            return "メモリが不足しました。短い動画や低解像度のファイルでお試しください。";
        String msg=error==null||error.getMessage()==null?"":error.getMessage();
        if(msg.contains("音声トラック")||msg.contains("コンテナ")||
           msg.contains("サンプリング周波数")||msg.contains("PCM音声形式")||
           msg.contains("音階を十分")||
           msg.contains("大きすぎ")||msg.contains("長すぎ")||
           msg.contains("デコード")||msg.contains("停止")||
           msg.contains("対応")||msg.contains("キャンセル"))
            return msg;
        return "読み込み中にエラーが発生しました。ファイルの音声形式と空き容量を確認してください。"+
            (msg.isEmpty()?"":"\n詳細: "+msg);
    }
}
