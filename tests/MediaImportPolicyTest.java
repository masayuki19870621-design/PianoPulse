package jp.pianopulse;
public final class MediaImportPolicyTest {
    static void ok(boolean x){if(!x)throw new AssertionError("Import policy");}
    public static void main(String[] args){
        ok(MediaImportPolicy.isAudio("audio/mp4a-latm"));
        ok(MediaImportPolicy.isVideo("video/avc"));
        ok(!MediaImportPolicy.isAudio("video/avc"));
        ok(MediaImportPolicy.checkSize(MediaImportPolicy.MAX_BYTES)==null);
        ok(MediaImportPolicy.checkSize(MediaImportPolicy.MAX_BYTES+1).contains("512MB"));
        ok(MediaImportPolicy.checkDuration(MediaImportPolicy.MAX_DURATION_US)==null);
        ok(MediaImportPolicy.checkDuration(MediaImportPolicy.MAX_DURATION_US+1).contains("12分"));
        ok(MediaImportPolicy.decoderError("audio/opus").contains("audio/opus"));
        ok(MediaImportPolicy.explain(new java.io.IOException("音声トラックがありません"))
            .contains("音声トラック"));
        ok(MediaImportPolicy.explain(new java.io.IOException("コンテナを読み取れません"))
            .contains("コンテナ"));
        ok(MediaImportPolicy.explain(new IllegalArgumentException(
            "非対応のPCM音声形式です")).contains("PCM音声形式"));
        ok(MediaImportPolicy.explain(new java.util.concurrent.CancellationException()).contains("キャンセル"));
        ok(MediaImportPolicy.explain(new OutOfMemoryError()).contains("メモリ"));
        System.out.println("PASS: import media MIME, limits, diagnostic and cancellation policy");
    }
}
