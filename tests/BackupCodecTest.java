package jp.pianopulse;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Pure JVM: round-trip user data and reject malformed/hostile archives. */
public final class BackupCodecTest {
    private static void ok(boolean success,String message){
        if(!success)throw new AssertionError(message);
    }
    private static final String EDIT12=
        "PPEDIT2\n4200\n0,200,0,0,0\n4,620,0,0,4\n";
    private static final String EDIT24=
        "PPEDIT3\n4200\n24\n0,200,0,0,0\n13,620,1,500,13\n";
    static byte[] save(Map<String,?> source)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        BackupCodec.write(out,source);
        return out.toByteArray();
    }
    static void rejects(byte[] raw,String description)throws Exception{
        try{
            BackupCodec.read(new ByteArrayInputStream(raw));
            throw new AssertionError(description+" should be rejected");
        }catch(IOException expected){}
    }
    static byte[] hostile(String name,byte[] data)throws IOException{
        ByteArrayOutputStream b=new ByteArrayOutputStream();
        ZipOutputStream z=new ZipOutputStream(b);
        z.putNextEntry(new ZipEntry("format.txt"));
        z.write("PIANOPULSE_BACKUP_V1\n".getBytes(StandardCharsets.US_ASCII));
        z.closeEntry();
        z.putNextEntry(new ZipEntry(name));
        z.write(data);
        z.closeEntry();
        z.finish();z.close();
        return b.toByteArray();
    }
    public static void main(String[] args)throws Exception{
        Map<String,Object> values=new LinkedHashMap<>();
        values.put("visualSpeed",110);
        values.put("backgroundDim",45);
        values.put("keyboardKeys",24);
        values.put("autoQuality",true);
        values.put("stackedKeyboard",false);
        values.put("best0",96100);
        values.put("best-import-v2-004a-1-24-58382",77120);
        values.put("edited-v2:001ab:1",EDIT12);
        values.put("edited-v3-24:001ab:2",EDIT24);
        values.put("future-secret","do not copy");
        byte[] zip=save(values);
        Map<String,Object> decoded=BackupCodec.read(new ByteArrayInputStream(zip));
        ok(decoded.size()==values.size()-1,"only app-compatible values exported");
        for(String key:decoded.keySet())
            ok(values.get(key).equals(decoded.get(key)),"roundtrip "+key);
        ok(!decoded.containsKey("future-secret"),"no unknown preferences leaked");

        Map<String,Object> invalid=new LinkedHashMap<>(values);
        invalid.put("edited-v3-24:001ab:2",EDIT12);
        try{save(invalid);throw new AssertionError("invalid 24-note header exported");}
        catch(IOException expected){}
        invalid=new LinkedHashMap<>(values);
        invalid.put("edited-v2:001ab:1","this is not a chart");
        try{save(invalid);throw new AssertionError("invalid edit exported");}
        catch(IOException expected){}

        rejects(hostile("../prefs.properties",new byte[]{1,2,3}),
            "path traversal");
        rejects(hostile("prefs.properties",
            "S:edited-v2:123=bad chart\n".getBytes(StandardCharsets.US_ASCII)),
            "malformed edited chart");
        rejects(hostile("prefs.properties",
            "B:autoQuality=yes\n".getBytes(StandardCharsets.US_ASCII)),
            "invalid boolean");
        rejects(hostile("prefs.properties",
            "S:best0=999\n".getBytes(StandardCharsets.US_ASCII)),
            "incorrect score type");
        rejects(hostile("prefs.properties",
            "I:best0=-123\n".getBytes(StandardCharsets.US_ASCII)),
            "negative score");
        rejects(hostile("prefs.properties",
            "S:unknown-key=xyz\n".getBytes(StandardCharsets.US_ASCII)),
            "unknown preference");
        byte[] truncated=new byte[25];
        System.arraycopy(zip,0,truncated,0,truncated.length);
        rejects(truncated,"truncated ZIP");
        System.out.println("PASS: portable backup roundtrip, both edit formats and defensive validation");
    }
}
