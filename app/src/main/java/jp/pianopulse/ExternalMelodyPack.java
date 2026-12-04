package jp.pianopulse;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Reads a user-approved, bounded six-difficulty melody chart pack.
 * It never reads source audio from the ZIP; media SHA256 must match the
 * currently imported song before ANY saved chart can be overwritten.
 */
final class ExternalMelodyPack {
    static final String HEADER="PPMELODY1";
    private static final int MAX_FILE_BYTES=160_000;
    private static final int MAX_TOTAL_BYTES=1_200_000;
    private ExternalMelodyPack(){}

    static Map<Integer,EditableChart> read(InputStream input,
            String importedSha,long importedDuration,int keys) throws IOException {
        if(input==null||importedSha==null||importedSha.length()!=64)
            throw new IOException("先に元の音声・動画を取り込んでください。");
        PianoKeys.validate(keys);
        Map<String,String> contents=new HashMap<>();
        int total=0,entries=0;
        try(ZipInputStream zip=new ZipInputStream(input,StandardCharsets.UTF_8)){
            ZipEntry entry;
            while((entry=zip.getNextEntry())!=null){
                if(++entries>25 || entry.isDirectory())
                    throw new IOException("譜面パックのファイル構成が不正です。");
                String name=entry.getName();
                if(name.isEmpty() || name.contains("/") || name.contains("\\")
                    || name.contains(".."))
                    throw new IOException("ZIPに不正なパスが含まれています。");
                if(contents.containsKey(name))
                    throw new IOException("譜面ファイルが重複しています。");
                ByteArrayOutputStream buffer=new ByteArrayOutputStream();
                byte[] piece=new byte[4096];
                int n,one=0;
                while((n=zip.read(piece))!=-1){
                    one+=n;total+=n;
                    if(one>MAX_FILE_BYTES || total>MAX_TOTAL_BYTES)
                        throw new IOException("譜面ファイルが大きすぎます。");
                    buffer.write(piece,0,n);
                }
                if(name.equals("manifest.txt") || name.endsWith(".ppedit"))
                    contents.put(name,new String(buffer.toByteArray(),
                        StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }catch(IllegalArgumentException badZip){
            throw new IOException("譜面パックZIPを開けません。",badZip);
        }
        String manifest=contents.get("manifest.txt");
        if(manifest==null)throw new IOException("譜面パックの識別情報がありません。");
        String[] header=manifest.trim().split("\\n");
        if(header.length!=3 || !HEADER.equals(header[0]))
            throw new IOException("対応していない譜面パックです。");
        if(!importedSha.equalsIgnoreCase(header[1].trim()))
            throw new IOException("別の音声ファイル用の譜面です。元のMP3を取り込んでください。");
        final long declared;
        try{declared=Long.parseLong(header[2].trim());}
        catch(NumberFormatException error){throw new IOException("曲の長さが不正です。",error);}
        if(declared<1000 || Math.abs(declared-importedDuration)>2500)
            throw new IOException("元曲と譜面の長さが一致しません。");
        Map<Integer,EditableChart> result=new LinkedHashMap<>();
        for(int difficulty:ImportedChartBuilder.ORDER){
            String name=ImportedChartBuilder.NAMES[difficulty]+"_"+keys+"key.ppedit";
            String text=contents.get(name);
            if(text==null)throw new IOException("不足している譜面: "+name);
            String[] lines=text.split("\\n",4);
            if(lines.length<3)throw new IOException("ノーツが入っていません: "+name);
            if(!lines[1].equals(Long.toString(declared)))
                throw new IOException("譜面の音声長が一致しません: "+name);
            String adapted=lines[0]+"\\n"+importedDuration+"\\n"+lines[2]+
                (lines.length==4?"\\n"+lines[3]:"");
            try{
                result.put(difficulty,EditableChart.decode(adapted,
                    importedDuration,keys));
            }catch(IllegalArgumentException invalid){
                throw new IOException("譜面の読み込みエラー: "+name+": "+
                    invalid.getMessage(),invalid);
            }
        }
        return result;
    }
}
