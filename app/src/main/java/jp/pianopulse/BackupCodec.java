package jp.pianopulse;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Portable, versioned user-data archive.
 *
 * Exports app settings, best scores and imported-song edit snapshots ONLY.
 * NO song audio, video, external paths, picture artwork or app secrets.
 *
 * Limits, file allowlists and data types are checked before any prefs change.
 * This class is Android-independent so full round trips run on the JVM.
 */
final class BackupCodec {
    static final String FILE_NAME="PianoPulse-backup.zip";
    private static final String FORMAT="PIANOPULSE_BACKUP_V1";
    private static final String MANIFEST="format.txt";
    private static final String SETTINGS="prefs.properties";
    private static final int MAX_VALUES=3000,MAX_ENTRY=6*1024*1024;
    private static final int MAX_KEY=220,MAX_EDITS=150000;
    private static final String[] CONFIG={
        "offset","visualSpeed","noteSize","pianoHeight","effects",
        "backgroundDim","videoBackground","keyboardKeys","stackedKeyboard",
        "showFps","autoQuality","importedMelodyOnly","importedAutoVolume",
        "importedPerformanceMode","rhythmSoundMode","pianoPercent",
        "backingPercent"};
    private BackupCodec(){}
    private static boolean isConfiguration(String key){
        for(String config:CONFIG)if(config.equals(key))return true;
        return false;
    }
    static boolean allowed(String key){
        if(key==null || key.isEmpty() || key.length()>MAX_KEY)return false;
        if(isConfiguration(key) || key.equals("best0")||
           key.equals("best1")||key.equals("best2"))return true;
        if(!(key.startsWith("edited-v2:") ||
             key.startsWith("edited-v3-24:") ||
             key.startsWith("best-import-v2-")))return false;
        for(int i=0;i<key.length();i++){
            char x=key.charAt(i);
            if(!(x>='a'&&x<='z') && !(x>='A'&&x<='Z') &&
               !(x>='0'&&x<='9') && x!=':' && x!='-' &&
               x!='_' && x!='.')return false;
        }
        return true;
    }
    static boolean isEdited(String key){
        return key.startsWith("edited-v2:") ||
               key.startsWith("edited-v3-24:");
    }
    private static void validateValue(String key,Object value)throws IOException{
        if(!allowed(key) || value==null)
            throw new IOException("未対応の設定キーです");
        if(isEdited(key)){
            if(!(value instanceof String))throw new IOException("譜面形式が不正です");
            String txt=(String)value;
            if(txt.length()>MAX_EDITS)throw new IOException("譜面が大きすぎます");
            try{
                String[] header=txt.split("\\n",4);
                if(header.length<3)throw new IllegalArgumentException("missing chart");
                long duration=Long.parseLong(header[1]);
                int keys=key.startsWith("edited-v3-24:")?24:12;
                if(duration<100 || duration>60L*60L*1000L*6)
                    throw new IllegalArgumentException("duration");
                EditableChart.decode(txt,duration,keys);
            }catch(RuntimeException error){
                throw new IOException("編集譜面の検証に失敗しました: "+key,error);
            }
        }else if(key.equals("videoBackground")||key.equals("stackedKeyboard")||
                 key.equals("showFps")||key.equals("autoQuality")||
                 key.equals("importedMelodyOnly")||
                 key.equals("importedAutoVolume")||
                 key.equals("importedPerformanceMode")||
                 key.equals("rhythmSoundMode")){
            if(!(value instanceof Boolean))throw new IOException("真偽値が不正です");
        }else{
            if(!(value instanceof Integer))throw new IOException("数値が不正です");
            if(key.startsWith("best") && ((Integer)value)<0)
                throw new IOException("ベストスコアが不正です");
        }
    }
    private static Map<String,Object> normalized(Map<String,?> source)throws IOException{
        Map<String,Object> out=new LinkedHashMap<>();
        for(Map.Entry<String,?> entry:source.entrySet()){
            String key=entry.getKey();
            if(!allowed(key))continue; // Never export unrecognized/private app values.
            validateValue(key,entry.getValue());
            out.put(key,entry.getValue());
            if(out.size()>MAX_VALUES)throw new IOException("データ件数が多すぎます");
        }
        return out;
    }
    static int write(OutputStream destination,Map<String,?> values)throws IOException{
        Map<String,Object> entries=normalized(values);
        Properties props=new Properties();
        for(Map.Entry<String,Object> entry:entries.entrySet()){
            Object val=entry.getValue();
            String type=val instanceof String?"S:":val instanceof Boolean?"B:":"I:";
            props.setProperty(type+entry.getKey(),String.valueOf(val));
        }
        ByteArrayOutputStream data=new ByteArrayOutputStream();
        props.store(data,"PianoPulse settings, scores and edit snapshots; audio excluded");
        if(data.size()>MAX_ENTRY)throw new IOException("バックアップ内容が大きすぎます");
        ZipOutputStream zip=new ZipOutputStream(destination);
        put(zip,MANIFEST,(FORMAT+"\n").getBytes(StandardCharsets.US_ASCII));
        put(zip,SETTINGS,data.toByteArray());
        zip.finish();
        zip.flush();
        return entries.size();
    }
    private static void put(ZipOutputStream zip,String name,byte[] bytes)throws IOException{
        zip.putNextEntry(new ZipEntry(name));
        zip.write(bytes);
        zip.closeEntry();
    }
    private static byte[] bounded(InputStream in,int max)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        byte[] buffer=new byte[8192];
        int n;
        while((n=in.read(buffer))!=-1){
            if(out.size()+n>max)throw new IOException("バックアップの展開サイズが大きすぎます");
            out.write(buffer,0,n);
        }
        return out.toByteArray();
    }
    static Map<String,Object> read(InputStream source)throws IOException{
        ZipInputStream zip=new ZipInputStream(source);
        byte[] manifest=null,settings=null;
        int count=0;
        ZipEntry entry;
        while((entry=zip.getNextEntry())!=null){
            count++;
            String name=entry.getName();
            if(count>2 || entry.isDirectory() ||
                !(MANIFEST.equals(name)||SETTINGS.equals(name)))
                throw new IOException("不明なファイルが含まれています");
            byte[] bytes=bounded(zip,MAX_ENTRY);
            if(MANIFEST.equals(name)){
                if(manifest!=null)throw new IOException("重複したヘッダーです");
                manifest=bytes;
            }else{
                if(settings!=null)throw new IOException("重複した設定です");
                settings=bytes;
            }
            zip.closeEntry();
        }
        if(manifest==null||settings==null ||
            !(FORMAT+"\n").equals(new String(manifest,StandardCharsets.US_ASCII)))
            throw new IOException("対応していないバックアップ形式です");
        Properties props=new Properties();
        props.load(new ByteArrayInputStream(settings));
        if(props.size()>MAX_VALUES)throw new IOException("データ件数が多すぎます");
        Map<String,Object> out=new LinkedHashMap<>();
        for(String typed:props.stringPropertyNames()){
            if(typed.length()<3 || typed.charAt(1)!=':')
                throw new IOException("設定タイプが不正です");
            String key=typed.substring(2),raw=props.getProperty(typed);
            if(!allowed(key)||out.containsKey(key))
                throw new IOException("不正または重複した設定です");
            Object value;
            try{
                switch(typed.charAt(0)){
                    case 'S':value=raw;break;
                    case 'I':value=Integer.valueOf(raw);break;
                    case 'B':
                        if(!"true".equals(raw) && !"false".equals(raw))
                            throw new IllegalArgumentException("boolean");
                        value=Boolean.valueOf(raw);break;
                    default:throw new IllegalArgumentException("type");
                }
                validateValue(key,value);
            }catch(IllegalArgumentException exception){
                throw new IOException("値が不正です: "+key,exception);
            }
            out.put(key,value);
        }
        return out;
    }
}
