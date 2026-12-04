package jp.pianopulse;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public final class ExternalMelodyPackTest {
    private static final String SHA=
        "1234567890abcdef1234567890abcdef1234567890abcdef1234567890abcdef";
    private static final long LENGTH=239804;
    private static void check(boolean condition,String why){
        if(!condition)throw new AssertionError(why);
    }
    private static void entry(ZipOutputStream out,String name,String content)
            throws IOException{
        out.putNextEntry(new ZipEntry(name));
        out.write(content.getBytes(StandardCharsets.UTF_8));
        out.closeEntry();
    }
    private static byte[] pack(String hash,boolean addUnsafe)throws IOException{
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try(ZipOutputStream zip=new ZipOutputStream(bytes)){
            entry(zip,"manifest.txt","PPMELODY1\n"+hash+"\n"+LENGTH+"\n");
            for(int keys:new int[]{12,24}){
                for(int level:ImportedChartBuilder.ORDER){
                    String name=ImportedChartBuilder.NAMES[level]+
                        "_"+keys+"key.ppedit";
                    String edit=(keys==24?"PPEDIT3\n"+LENGTH+"\n24\n":
                        "PPEDIT2\n"+LENGTH+"\n")+
                        "9,200,0,0,9\n11,800,0,0,11\n";
                    entry(zip,name,edit);
                }
            }
            if(addUnsafe)entry(zip,"../bad.txt","evil");
        }
        return bytes.toByteArray();
    }
    private static boolean throwsIOException(byte[] zip,String hash,int keys){
        try{
            ExternalMelodyPack.read(new ByteArrayInputStream(zip),hash,LENGTH,keys);
            return false;
        }catch(IOException expected){return true;}
    }
    public static void main(String[] args)throws Exception{
        byte[] good=pack(SHA,false);
        Map<Integer,EditableChart> wide=ExternalMelodyPack.read(
            new ByteArrayInputStream(good),SHA,LENGTH,24);
        check(wide.size()==6,"all six score levels");
        check(wide.get(ImportedChartBuilder.HARD).keyCount()==24,
            "24 keyboard map selected");
        check(wide.get(ImportedChartBuilder.START).count()==2,
            "note data is read");
        Map<Integer,EditableChart> narrow=ExternalMelodyPack.read(
            new ByteArrayInputStream(good),SHA,LENGTH,12);
        check(narrow.size()==6 &&
            narrow.get(ImportedChartBuilder.EASY).keyCount()==12,
            "12 keyboard map selected");
        Map<Integer,EditableChart> corrected=ExternalMelodyPack.read(
            new ByteArrayInputStream(good),SHA,LENGTH-220,24);
        check(corrected.get(ImportedChartBuilder.NORMAL).duration()==LENGTH-220,
            "small decoder duration mismatch normalized");
        check(throwsIOException(good,
            "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",24),
            "different source SHA must never import");
        check(throwsIOException(pack(SHA,true),SHA,24),
            "zip traversal refused");
        boolean wrongLength=false;
        try{
            ExternalMelodyPack.read(
                new ByteArrayInputStream(good),SHA,LENGTH-3500,24);
        }catch(IOException expected){wrongLength=true;}
        check(wrongLength,"different duration rejected");
        System.out.println("PASS: six-level melody pack, keyboard variants, duration adaptation, SHA safety");
    }
}
